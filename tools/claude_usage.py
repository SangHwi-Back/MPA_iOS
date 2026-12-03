#!/usr/bin/env python3
"""Claude Code 세션 기록(JSONL)에서 토큰 사용량과 로컬 LLM 위임 비중을 뽑는다.

사용법:
    python3 tools/claude_usage.py                # 이 프로젝트의 모든 세션
    python3 tools/claude_usage.py --top 10       # 최근 10개 세션만
    python3 tools/claude_usage.py --csv out.csv  # 세션별 표를 CSV로도 저장

기록 위치: ~/.claude/projects/<프로젝트 경로의 / 를 - 로 바꾼 이름>/
  <세션 id>.jsonl                    메인 대화
  <세션 id>/subagents/agent-*.jsonl  서브에이전트 대화

읽기만 하고, 외부로 아무것도 보내지 않는다.
"""
import argparse
import collections
import csv
import json
import os
import sys
from pathlib import Path

LOCAL_PREFIX = "mcp__local-llm__"

# 입력 토큰 1개 가격을 1로 둔 상대 가중치 (Anthropic 요금 비율: 캐시 생성 1.25배, 캐시 읽기 0.1배, 출력 5배).
WEIGHT = {"input": 1.0, "cache_create": 1.25, "cache_read": 0.1, "output": 5.0}


def project_dir() -> Path:
    root = os.popen("git rev-parse --show-toplevel 2>/dev/null").read().strip() or os.getcwd()
    return Path.home() / ".claude" / "projects" / root.replace("/", "-").replace("_", "-")


def usage_of(msg: dict) -> dict:
    """assistant 메시지 하나의 토큰. 실제 값은 usage.iterations 에 있고 바깥 값은 0일 때가 있다."""
    u = msg.get("usage") or {}
    its = u.get("iterations") or [u]
    out = collections.Counter()
    for it in its:
        out["input"] += it.get("input_tokens", 0) or 0
        out["cache_create"] += it.get("cache_creation_input_tokens", 0) or 0
        out["cache_read"] += it.get("cache_read_input_tokens", 0) or 0
        out["output"] += it.get("output_tokens", 0) or 0
    return out


def text_len(content) -> tuple[int, int]:
    """tool_result 내용의 (글자 수, 이미지 수)."""
    if isinstance(content, str):
        return len(content), 0
    chars = images = 0
    for c in content or []:
        if c.get("type") == "text":
            chars += len(c.get("text", ""))
        elif c.get("type") == "image":
            images += 1
    return chars, images


SEEN = set()  # 이어하기·포크·압축된 세션은 앞 세션의 메시지를 복사해 오므로, 모든 파일에 걸쳐 message.id 로 한 번만 센다


def scan(path: Path) -> dict:
    """JSONL 하나를 읽어 합계를 만든다."""
    usage_by_id = {}                       # 같은 응답이 블록마다 여러 줄로 나뉘므로 message.id 로 중복 제거
    claimed = set()                        # 이 파일이 처음 센 message.id
    tool_name_by_id = {}
    calls = collections.Counter()          # 도구별 호출 수
    sent = collections.Counter()           # 도구 호출 인자 글자 수 (Claude 출력 토큰으로 나간다)
    result_chars = collections.Counter()   # 도구 결과 글자 수 (다음 턴부터 Claude 입력 맥락이 된다)
    result_images = collections.Counter()
    title = ""
    for line in path.open(encoding="utf-8", errors="replace"):
        try:
            d = json.loads(line)
        except json.JSONDecodeError:
            continue
        t = d.get("type")
        if t == "custom-title":
            title = d.get("customTitle", title)
        elif t == "assistant":
            m = d.get("message") or {}
            mid = m.get("id") or id(d)
            if m.get("model") == "<synthetic>":   # 앱이 만든 빈 응답. 토큰 0
                continue
            if mid in SEEN and mid not in claimed:  # 다른 세션에서 이미 센 메시지
                continue
            SEEN.add(mid)
            claimed.add(mid)
            usage_by_id[mid] = usage_of(m)
            for c in m.get("content") or []:
                if c.get("type") == "tool_use":
                    name = c.get("name", "?")
                    tool_name_by_id[c.get("id")] = name
                    calls[name] += 1
                    sent[name] += len(json.dumps(c.get("input", {}), ensure_ascii=False))
        elif t == "user":
            content = (d.get("message") or {}).get("content")
            if isinstance(content, list):
                for c in content:
                    if c.get("type") == "tool_result":
                        name = tool_name_by_id.get(c.get("tool_use_id"))
                        if name is None:  # 호출이 다른 세션에서 복사돼 온 기록. 그 세션에서 이미 셈
                            continue
                        ch, im = text_len(c.get("content"))
                        result_chars[name] += ch
                        result_images[name] += im
    tokens = collections.Counter()
    for u in usage_by_id.values():
        tokens.update(u)
    return dict(title=title, tokens=tokens, calls=calls, sent=sent,
                result_chars=result_chars, result_images=result_images, turns=len(usage_by_id))


def weighted(tok: collections.Counter) -> float:
    return sum(tok[k] * w for k, w in WEIGHT.items())


def merge(a: dict, b: dict) -> None:
    for k in ("tokens", "calls", "sent", "result_chars", "result_images"):
        a[k].update(b[k])
    a["turns"] += b["turns"]


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--dir", type=Path, default=None, help="기록 폴더 (기본: 이 git 프로젝트의 폴더)")
    ap.add_argument("--top", type=int, default=0, help="최근 N개 세션만")
    ap.add_argument("--csv", type=Path, default=None)
    args = ap.parse_args()

    base = args.dir or project_dir()
    if not base.is_dir():
        sys.exit(f"기록 폴더 없음: {base}")
    # 오래된 세션부터 읽어야 복사된 메시지가 원래 세션 몫으로 남는다. 출력은 최신순.
    files = sorted(base.glob("*.jsonl"), key=lambda p: p.stat().st_mtime)

    rows = []
    total_tokens = collections.Counter()
    total_tools = collections.Counter()
    total_result = collections.Counter()
    total_images = collections.Counter()
    for f in files:
        main_ = scan(f)
        sub = dict(title="", tokens=collections.Counter(), calls=collections.Counter(),
                   sent=collections.Counter(), result_chars=collections.Counter(),
                   result_images=collections.Counter(), turns=0)
        for sf in (f.with_suffix("") / "subagents").glob("*.jsonl"):
            merge(sub, scan(sf))
        both = {k: (main_[k].copy() if hasattr(main_[k], "copy") else main_[k]) for k in main_}
        merge(both, sub)
        if weighted(both["tokens"]) == 0:
            continue
        local_calls = sum(v for k, v in both["calls"].items() if k.startswith(LOCAL_PREFIX))
        local_sent = sum(v for k, v in both["sent"].items() if k.startswith(LOCAL_PREFIX))
        local_back = sum(v for k, v in both["result_chars"].items() if k.startswith(LOCAL_PREFIX))
        all_calls = sum(both["calls"].values())
        rows.append({
            "date": __import__("datetime").datetime.fromtimestamp(f.stat().st_mtime).strftime("%m-%d"),
            "session": f.stem[:8],
            "title": (main_["title"] or "")[:28],
            "weighted_k": round(weighted(both["tokens"]) / 1000),
            "main_k": round(weighted(main_["tokens"]) / 1000),
            "sub_k": round(weighted(sub["tokens"]) / 1000),
            "output_k": round(both["tokens"]["output"] / 1000),
            "tool_calls": all_calls,
            "local_calls": local_calls,
            "local_pct": round(100 * local_calls / all_calls, 1) if all_calls else 0,
            "local_sent_kchar": round(local_sent / 1000, 1),
            "local_back_kchar": round(local_back / 1000, 1),
        })
        total_tokens.update(both["tokens"])
        total_tools.update(both["calls"])
        total_result.update(both["result_chars"])
        total_images.update(both["result_images"])

    rows.reverse()
    if args.top:
        rows = rows[: args.top]

    # 1) 세션별 표
    cols = list(rows[0].keys()) if rows else []
    print("## 세션별 (weighted_k = 입력 토큰 환산 천 단위, main/sub = 메인/서브에이전트)")
    print(" | ".join(cols))
    for r in rows:
        print(" | ".join(str(r[c]) for c in cols))

    # 2) 토큰 종류별: 비용이 어디서 나는가
    tw = weighted(total_tokens) or 1
    print("\n## 토큰 종류별 (전체)")
    print("kind | tokens_k | weighted_share")
    for k, w in WEIGHT.items():
        print(f"{k} | {total_tokens[k]/1000:.0f} | {100*total_tokens[k]*w/tw:.0f}%")

    # 3) 도구별: 무엇이 맥락을 키우는가
    print("\n## 도구별 합계 (결과 글자 수 큰 순)")
    print("tool | calls | result_kchar | images")
    for name, ch in total_result.most_common(15):
        print(f"{name} | {total_tools[name]} | {ch/1000:.0f} | {total_images[name]}")

    if args.csv:
        with args.csv.open("w", newline="", encoding="utf-8") as fp:
            w = csv.DictWriter(fp, fieldnames=cols)
            w.writeheader()
            w.writerows(rows)
        print(f"\nCSV: {args.csv}")


if __name__ == "__main__":
    main()
