#!/bin/bash
set -e

PROJECT_SLUG="$1"
PROMPT="$2"

PROJECT_DIR="./workspace/$PROJECT_SLUG"

mkdir -p "$PROJECT_DIR"

# Surandam paskutinę versiją
LAST_VERSION=""
LAST_NUM=0
for candidate in "$PROJECT_DIR"/v*; do
    [ -d "$candidate" ] && [ ! -L "$candidate" ] || continue
    NAME=$(basename "$candidate")
    [[ "$NAME" =~ ^v[0-9]+$ ]] || continue
    CANDIDATE_NUM=${NAME#v}
    CANDIDATE_NUM=$((10#$CANDIDATE_NUM))
    if (( CANDIDATE_NUM > LAST_NUM )); then
        LAST_NUM=$CANDIDATE_NUM
        LAST_VERSION=$candidate
    fi
done

if [ -z "$LAST_VERSION" ]; then
    # Pirma versija
    VERSION="v1"
    NEW_DIR="$PROJECT_DIR/$VERSION"

    mkdir -p "$NEW_DIR"

    # Čia vėliau kopijuosim tavo eshop template
    # cp -R ./templates/eshop/. "$NEW_DIR/"
else
    LAST_NAME=$(basename "$LAST_VERSION")
    NEXT_NUM=$((LAST_NUM + 1))

    VERSION="v$NEXT_NUM"
    NEW_DIR="$PROJECT_DIR/$VERSION"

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
echo "Project: $PROJECT_SLUG"
echo "Version: $VERSION"
echo "Workspace: $NEW_DIR"
