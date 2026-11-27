#!/bin/bash
set -e

USER_ID="$1"
PROMPT="$2"

USER_DIR="./workspace/$USER_ID"

mkdir -p "$USER_DIR"

# Surandam paskutinę versiją
LAST_VERSION=$(find "$USER_DIR" -maxdepth 1 -type d -name 'v[0-9][0-9][0-9]' \
  | sort \
  | tail -1)

if [ -z "$LAST_VERSION" ]; then
    # Pirma versija
    VERSION="v001"
    NEW_DIR="$USER_DIR/$VERSION"

    mkdir -p "$NEW_DIR"

    # Čia vėliau kopijuosim tavo eshop template
    # cp -R ./templates/eshop/. "$NEW_DIR/"
else
    LAST_NAME=$(basename "$LAST_VERSION")
    LAST_NUM=${LAST_NAME#v}

    NEXT_NUM=$((10#$LAST_NUM + 1))

    VERSION=$(printf "v%03d" "$NEXT_NUM")
    NEW_DIR="$USER_DIR/$VERSION"

    echo "Copy: $LAST_NAME -> $VERSION"

    cp -R "$LAST_VERSION" "$NEW_DIR"
fi

echo "New version: $VERSION"

WORKSPACE_PATH="$NEW_DIR" \
docker compose run --rm -T codex \
"$PROMPT" \
< /dev/null

echo ""
echo "DONE"
echo "User: $USER_ID"
echo "Version: $VERSION"
echo "Workspace: $NEW_DIR"