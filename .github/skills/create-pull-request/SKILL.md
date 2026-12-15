---
name: create-pull-request
description: Creates and opens a GitHub pull request from the current branch or staged/unstaged changes. Use whenever the user asks to open a PR, create a pull request, submit changes for review, or push a branch and open a PR.
---

# Create Pull Request

Follow this workflow whenever asked to create or open a pull request.

## 1. Pre-flight Checks & Branch Preparation
1. Check the current Git status and branch using `git status` and `git branch --show-current`.
2. Ensure changes are not committed directly to `main` or `master`. If currently on the default branch, create and switch to a descriptive feature or fix branch (e.g., `feat/<short-topic>` or `fix/<short-topic>`).
3. Stage and commit any uncommitted changes with a clear, concise commit message following the repository's commit conventions.
4. Push the branch to the remote repository (`git push -u origin HEAD`).

## 2. Inspect Repository Guidelines
1. Check if `.github/pull_request_template.md` (or `.github/PULL_REQUEST_TEMPLATE/`) exists in the repository.
2. Check `CONTRIBUTING.md` or `.github/copilot-instructions.md` for any required PR title formats, labels, or checklists.

## 3. Draft Title & Description
1. Review the commits and diff against the base branch (`git log main..HEAD` and `git diff main...HEAD`).
2. Write a concise, descriptive PR title.
3. Draft the PR description body:
   - **Mandatory Rule:** The very first character of the PR description body **must** be the robot emoji (`🤖`) followed by a space and a brief note indicating it was opened by an agent (e.g., `🤖 *Opened by a Copilot agent.*`), followed by a blank line.
   - If a PR template exists, populate its sections immediately below the robot emoji header.
   - Otherwise, organize the description with:
     - **Summary:** High-level explanation of what changed and why.
     - **Changes:** Bulleted list of key modifications.
     - **Testing:** How the changes were verified.

### Example Description Output
```markdown
🤖 *Opened by a Copilot agent.*

## Summary
Adds user session timeout handling to prevent stale authentication tokens.

## Changes
- Added expiration check in `authMiddleware.ts`
- Added unit tests covering expired and valid token states

## Testing
- Ran `npm test` — all test suites passing.
