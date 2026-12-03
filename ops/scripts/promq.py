#!/usr/bin/env python3
"""Мини-клиент Prometheus HTTP API для быстрой проверки PromQL из терминала.

Использование:
    python ops/scripts/promq.py 'sum(rate(http_server_requests_seconds_count{job="orders-service"}[1m]))'

Печатает по одной строке на серию: метки -> значение.
Для интерактивной работы удобнее UI: http://127.0.0.1:9090/graph
"""
import json
import sys
import urllib.parse
import urllib.request

BASE = "http://localhost:9090/api/v1/query"


def main() -> int:
    if len(sys.argv) < 2:
        print(__doc__)
        return 2
    expr = sys.argv[1]
    url = BASE + "?query=" + urllib.parse.quote(expr)
    try:
        with urllib.request.urlopen(url, timeout=15) as resp:
            payload = json.load(resp)
    except Exception as exc:  # noqa: BLE001 - для учебного скрипта этого достаточно
        print(f"ошибка запроса: {exc}")
        return 1

    if payload.get("status") != "success":
        print("ошибка Prometheus:", payload.get("error"))
        return 1

    result = payload["data"]["result"]
    if not result:
        print("(пустой результат)")
        return 0

    for item in result:
        labels = {
            k: v
            for k, v in item["metric"].items()
            if k not in ("job", "instance", "application", "env", "service")
        }
        name = item["metric"].get("__name__", "")
        value = item["value"][1]
        try:
            value = f"{float(value):.6g}"
        except ValueError:
            pass
        prefix = f"{name} " if name else ""
        suffix = f" {labels}" if labels else ""
        print(f"{prefix}{value}{suffix}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
