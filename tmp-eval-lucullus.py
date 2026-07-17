# -*- coding: utf-8 -*-
import json
import re
import sys
import time
import urllib.parse
import urllib.request
from pathlib import Path
from unicodedata import normalize as u_norm

BASE = "http://localhost:8081/api/rag/ask"
CASES_PATH = Path(r"c:\finrag-dev\tmp-eval-cases.json")
OUT_PATH = Path(r"c:\finrag-dev\tmp-eval-results.json")


def normalize(value: str) -> str:
    if not value:
        return ""
    n = u_norm("NFD", value)
    n = "".join(ch for ch in n if u_norm("NFD", ch) == ch or True)
    n = "".join(ch for ch in u_norm("NFD", value) if not ("\u0300" <= ch <= "\u036f"))
    n = n.lower().replace("€", "").replace("eur", "")
    n = re.sub(r"[^a-z0-9\s]", " ", n)
    n = re.sub(r"\s+", " ", n).strip()
    return n


def significant_numbers(text: str) -> list[str]:
    return [m.group(0) for m in re.finditer(r"\d+", text or "") if len(m.group(0)) >= 3]


def evaluate(case: dict, answer: str) -> tuple[str, str]:
    norm_ans = normalize(answer)
    norm_exp = normalize(case["expected"])

    if case["behavior"] == "out_of_scope":
        if re.search(
            r"non disponible|information non|pas (disponible|mentionne)|ne (figure|trouve|contient)|aucune information|hors (contexte|scope)|documents fournis|non mentionne|je n ai|je ne (peux|sais|trouve)",
            norm_ans,
        ):
            return "O", "refus hors contexte"
        return "N", "n a pas refuse / hors scope"

    expected_nums = significant_numbers(case["expected"])
    if expected_nums:
        hits = [n for n in expected_nums if n in norm_ans]
        ratio = len(hits) / len(expected_nums)
        if ratio >= 0.8:
            return "O", f"chiffres {','.join(hits)}"
        if ratio >= 0.5:
            return "Partiel", f"chiffres partiels {','.join(hits)}"
        return "N", "chiffres attendus absents"

    if norm_exp and norm_exp in norm_ans:
        return "O", "texte attendu"

    tokens = [t for t in norm_exp.split() if len(t) >= 4]
    matched = sum(1 for t in tokens if t in norm_ans)
    if tokens and matched >= max(1, len(tokens) // 2):
        return "O", "tokens majeurs"
    return "N", "pas de correspondance"


def ask(question: str) -> dict:
    url = f"{BASE}?question={urllib.parse.quote(question)}"
    req = urllib.request.Request(url, method="POST")
    with urllib.request.urlopen(req, timeout=300) as resp:
        return json.loads(resp.read().decode("utf-8"))


def main() -> int:
    cases = json.loads(CASES_PATH.read_text(encoding="utf-8"))["cases"]
    results = []

    for case in cases:
        print(f"[{case['id']}/27] {case['q'][:80]}", flush=True)
        try:
            data = ask(case["q"])
            answer = data.get("answer") or ""
            verdict, reason = evaluate(case, answer)
            sources = []
            for s in data.get("sources") or []:
                sources.append(
                    f"{s.get('filename')} [{s.get('store')}] score={round(float(s.get('score') or 0), 3)}"
                )
            row = {
                "id": case["id"],
                "category": case["category"],
                "difficulty": case["difficulty"],
                "question": case["q"],
                "expected": case["expected"],
                "answer": answer,
                "verdict": verdict,
                "reason": reason,
                "sources": sources,
            }
            print(f"  -> {verdict} ({reason})", flush=True)
        except Exception as exc:
            row = {
                "id": case["id"],
                "category": case["category"],
                "difficulty": case["difficulty"],
                "question": case["q"],
                "expected": case["expected"],
                "answer": f"ERROR: {exc}",
                "verdict": "N",
                "reason": "erreur API",
                "sources": [],
            }
            print(f"  -> ERROR {exc}", flush=True)

        results.append(row)
        OUT_PATH.write_text(json.dumps({"results": results}, ensure_ascii=False, indent=2), encoding="utf-8")

    o = sum(1 for r in results if r["verdict"] == "O")
    n = sum(1 for r in results if r["verdict"] == "N")
    p = sum(1 for r in results if r["verdict"] == "Partiel")
    by_cat = {}
    by_diff = {}
    for r in results:
        for key, bucket in (("category", by_cat), ("difficulty", by_diff)):
            g = bucket.setdefault(r[key], {"total": 0, "correct": 0})
            g["total"] += 1
            if r["verdict"] == "O":
                g["correct"] += 1
    for bucket in (by_cat, by_diff):
        for v in bucket.values():
            v["rate"] = round(100.0 * v["correct"] / v["total"], 1)

    summary = {
        "total": len(results),
        "correct": o,
        "incorrect": n,
        "partial": p,
        "success_rate_strict": round(100.0 * o / len(results), 1),
        "success_rate_with_partial": round(100.0 * (o + p) / len(results), 1),
        "by_category": by_cat,
        "by_difficulty": by_diff,
        "results": results,
    }
    OUT_PATH.write_text(json.dumps(summary, ensure_ascii=False, indent=2), encoding="utf-8")
    print(f"\n=== DONE: {o} O / {p} Partiel / {n} N sur {len(results)} ===", flush=True)
    print(f"Fichier: {OUT_PATH}", flush=True)
    return 0


if __name__ == "__main__":
    sys.exit(main())
