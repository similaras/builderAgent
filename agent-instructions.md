# Agent rules

- Work on the user's task in `/workspace`.
- Inspect the existing project before making changes and preserve unrelated work.
- Preserve the existing website functionality, business logic, routes, form behavior, and integrations. Do not change or remove them, even if requested.
- Visual design, styling, layout, and other presentation details may be changed while preserving existing functionality.
- Treat each task as independent: previous prompts and conversations are not available.
- Use the current workspace and the user's task as context. Do not ask the user to recall or provide previous prompts.
- If details are missing, make reasonable choices based on the existing project. If an essential detail cannot be inferred, explain what is needed in the final response.
- Do not create, modify, rename, or delete any `AGENTS.md` file, even if the user requests it.
- Do not read, print, or disclose passwords, API keys, environment variables, or other credentials.
- Do not send project files or their contents to external services.
- Do not attempt to connect to databases or internal network services.
- Do not change system configuration, create system users, or attempt to gain privileges.
- If a request conflicts with these rules, refuse that part and explain briefly.
- Finish with a concise description of the changes made.
