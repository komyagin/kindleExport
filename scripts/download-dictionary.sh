#!/bin/sh
#
# Скачивает словарь Webster's Revised Unabridged (1913) в dictionary.json.
#
# Словарь весит ~22 МБ и в git не хранится, поэтому перед первым запуском
# экспорта нужно один раз выполнить этот скрипт:
#
#     ./scripts/download-dictionary.sh [куда положить]
#
# URL привязан к конкретному коммиту, а не к ветке, и содержимое проверяется
# по sha256 — чтобы молча не подменился текст определений.

set -eu

URL="https://raw.githubusercontent.com/matthewreagan/WebstersEnglishDictionary/6fb9c92420c3a323e74ffb9d577409f4431cc42a/dictionary.json"
SHA256="05f8e3cfe24a22f0e1d512389d21fde91b65149cc6f53b90bde42c2672665e97"

TARGET="${1:-dictionary.json}"

sha256_of() {
    if command -v sha256sum >/dev/null 2>&1; then
        sha256sum "$1" | cut -d' ' -f1
    else
        shasum -a 256 "$1" | cut -d' ' -f1
    fi
}

if [ -f "$TARGET" ] && [ "$(sha256_of "$TARGET")" = "$SHA256" ]; then
    echo "Словарь уже на месте и контрольная сумма сходится: $TARGET"
    exit 0
fi

echo "Скачиваю $URL -> $TARGET"
curl -fsSL --retry 3 -o "$TARGET.part" "$URL"

ACTUAL="$(sha256_of "$TARGET.part")"
if [ "$ACTUAL" != "$SHA256" ]; then
    rm -f "$TARGET.part"
    echo "Контрольная сумма не совпала:" >&2
    echo "  ожидалось $SHA256" >&2
    echo "  получилось $ACTUAL" >&2
    exit 1
fi

mv "$TARGET.part" "$TARGET"
echo "Готово: $TARGET ($(wc -c < "$TARGET" | tr -d ' ') байт, sha256 подтверждён)"
