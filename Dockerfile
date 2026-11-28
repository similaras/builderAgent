FROM node:22-bookworm

RUN apt-get update \
    && apt-get install -y --no-install-recommends php-cli \
    && rm -rf /var/lib/apt/lists/*


RUN npm install -g @openai/codex

WORKDIR /workspace

ENTRYPOINT ["codex", "--ask-for-approval", "never", "exec", "--skip-git-repo-check", "--dangerously-bypass-approvals-and-sandbox"]
