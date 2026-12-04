# ProcureFlow — Git History Security Audit & Cleanup Plan

> **Important:** History rewriting has **NOT** been executed in this phase. Review this plan carefully and create an offline backup before running any destructive Git commands.

---

## 1. Audit Summary & Redacted Findings

A full scan of all commits (`git rev-list --all`), branches (`master`), file paths, and configuration history revealed:

| Finding | Severity | Affected File | Affected Commits | Current Status | Action Required |
| :--- | :--- | :--- | :--- | :--- | :--- |
| Literal local development DB password fallback | **Low / Hygiene** (prior dev credential) | `backend/src/main/resources/application.yaml` | `3edf55c` through `52fcc67` (removed in `3dba6f0`) | **Fixed in HEAD** (`${DB_PASSWORD}`) | Scrub from Git history before making repo public; rotate if ever reused |
| `JWT_SECRET`, `GEMINI_API_KEY`, `.env`, private keys, uploaded PDFs | None found | N/A | None | Clean across all commits | None |

- No `.env` file, `.p12`/`.pfx`/`.jks`/`.pem`/`.key` file, or `uploads/` binary was ever committed.
- `jwt-secret` and `api-key` in `application.yaml` used `${JWT_SECRET:}` and `${GEMINI_API_KEY:}` placeholders from their introduction.

---

## 2. Backup Strategy (Mandatory Before Rewrite)

Create a full mirror backup outside the working repository before touching history:

```powershell
git clone --mirror https://github.com/rajatgupta57/ProcureFlow.git C:\Users\rajat\ProcureFlow-backup.git
```

Verify the backup has all refs (`git --git-dir C:\Users\rajat\ProcureFlow-backup.git show-ref`) and keep it until post-cleanup verification is complete.

---

## 3. History Rewrite Procedure (`git filter-repo`)

Install `git-filter-repo` (`pip install git-filter-repo` or OS package manager), then run on a **fresh clone** (not your primary working copy):

1. Create a temporary local expressions file `C:\temp\replacements.txt` (do **not** save inside the repository) containing:
   ```text
   <REDACTED_OLD_DEV_PASSWORD>==>
   ```
   *(Replace `<REDACTED_OLD_DEV_PASSWORD>` with the literal string from commit `3edf55c:backend/src/main/resources/application.yaml` line 9, or replace the entire old line `password: ${DB_PASSWORD:...}` with `password: ${DB_PASSWORD}`.)*
2. Clone fresh and run `git filter-repo`:
   ```powershell
   git clone --no-local C:\Users\rajat\ProcureFlow C:\Users\rajat\ProcureFlow-clean
   cd C:\Users\rajat\ProcureFlow-clean
   git filter-repo --path backend/src/main/resources/application.yaml --replace-text C:\temp\replacements.txt
   ```
   *(Or run `--replace-text C:\temp\replacements.txt` across all paths so every historical blob containing that string is scrubbed.)*
3. Immediately delete `C:\temp\replacements.txt`.

---

## 4. Post-Cleanup Verification

Verify zero occurrences remain across all commits and refs:

```powershell
git log --all -S "<REDACTED_OLD_DEV_PASSWORD>" --oneline
git grep "<REDACTED_OLD_DEV_PASSWORD>" $(git rev-list --all)
```

Both commands must return **empty output**. Also run `.\backend\mvnw.cmd -f backend\pom.xml test` and `npm --prefix frontend run test` to confirm HEAD is unchanged.

---

## 5. Coordinated Remote Synchronization

1. Re-attach `origin` (which `git filter-repo` removes as a safety guard):
   ```powershell
   git remote add origin https://github.com/rajatgupta57/ProcureFlow.git
   ```
2. Force-push rewritten history (coordinate with any collaborators first):
   ```powershell
   git push --force-with-lease origin master
   ```
3. **GitHub Cache Note:** GitHub may cache old commit views by SHA for a period after force-pushing; if making the repository public after a rewrite, contact GitHub Support to purge cached views if needed, and rotate any credential that ever appeared in history.

---

## 6. Credential Rotation & Rollback

- **Rotation Checklist:** Ensure your local/staging PostgreSQL password, `JWT_SECRET`, and `GEMINI_API_KEY` are unique and never match any historical development value.
- **Rollback:** If anything goes wrong during the rewrite, restore from `C:\Users\rajat\ProcureFlow-backup.git`.
