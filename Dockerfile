FROM node:22-bookworm

RUN npm install -g @openai/codex

WORKDIR /workspace

ENTRYPOINT ["codex", "exec", "--skip-git-repo-check", "--dangerously-bypass-approvals-and-sandbox"]