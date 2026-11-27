FROM node:22-bookworm

RUN npm install -g @openai/codex

WORKDIR /workspace

ENTRYPOINT ["codex", "--ask-for-approval", "never", "exec", "--sandbox", "workspace-write", "--skip-git-repo-check"]
