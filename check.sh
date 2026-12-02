#!/usr/bin/env bash
# Проверка рейсов Ташкент -> Нукус на avtoticket.uz.
# Та же логика, что в src/main/kotlin/Main.kt, но без сборки — чтобы запуск
# в GitHub Actions занимал секунды и экономил минуты приватного репозитория.
set -euo pipefail

FROM_ID="1726"     # Ташкент
TO_ID="1735225"    # Нукус
TARGET_DATES=("2026-12-26")

send_telegram() {
  if [[ -z "${TG_TOKEN:-}" || -z "${TG_CHAT_ID:-}" ]]; then
    echo "TG_TOKEN/TG_CHAT_ID не заданы, сообщение не отправлено: $1"
    return 1
  fi
  local out
  if ! out=$(curl -sS -m 30 --fail-with-body \
      "https://api.telegram.org/bot${TG_TOKEN}/sendMessage" \
      --data-urlencode "chat_id=${TG_CHAT_ID}" \
      --data-urlencode "text=$1"); then
    echo "Telegram ответил ошибкой: $out"
    return 1
  fi
}

if [[ "${TEST_MESSAGE:-}" == "true" ]]; then
  send_telegram "✅ Тестовое сообщение AvtoTicketChecker. Трекер Ташкент → Нукус на ${TARGET_DATES[*]} работает."
  echo "Тестовое сообщение отправлено."
  exit 0
fi

payload=$(jq -nc --arg date "${TARGET_DATES[0]}" --arg from "$FROM_ID" --arg to "$TO_ID" \
  '{date: $date, from: $from, to: $to, days: 2}')

# Без Origin/Referer API отвечает 403.
if ! body=$(curl -sS -m 30 --fail-with-body -X POST "https://wapi.avtoticket.uz/api/api-trips" \
    -H "Content-Type: application/json" \
    -H "Accept: application/json" \
    -H "Origin: https://avtoticket.uz" \
    -H "Referer: https://avtoticket.uz/" \
    -d "$payload"); then
  echo "Ошибка API: $(head -c 300 <<<"$body")"
  exit 1
fi

for date in "${TARGET_DATES[@]}"; do
  flag="sent_flag_${date}.txt"
  if [[ -f "$flag" ]]; then
    echo "Для $date уведомление уже было. Пропускаем."
    continue
  fi

  trips=$(jq --arg d "$date" '[.data[]? | select(.name == $d) | .trips[]?] | length' <<<"$body")
  free=$(jq --arg d "$date" \
    '[.data[]? | select(.name == $d) | .trips[]? | ([.seats - .sold_seats, 0] | max)] | add // 0' <<<"$body")

  if (( trips == 0 )); then
    echo "На $date рейсов пока нет."
  elif (( free > 0 )); then
    send_telegram "🔥 Найдено! Ташкент → Нукус, $date. Рейсов: $trips, свободных мест: $free. Срочно покупай!
https://avtoticket.uz/trips/$FROM_ID/$TO_ID/$date"
    touch "$flag"
    echo "Уведомление для $date отправлено."
  else
    echo "На $date есть рейсы ($trips), но все места проданы."
  fi
done
