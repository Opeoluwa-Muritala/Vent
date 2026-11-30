# Repository injection and malware guard

The versioned rules are in `config/security-rules.json`. The scanner rejects
native executable payloads (including renamed payloads), suspicious encoded
shell commands, download-to-shell pipelines, JavaScript obfuscation/dynamic
execution, package install payloads, active SVG content, credential-like
secrets, unapproved hidden paths, symlinks, and oversized/uninspectable source.
The Gradle wrapper and vendored QR decoder have exact SHA-256 pins.

Diagnostics identify the path, line and rule without printing a secret value.
The guard only reads Git blobs. It never executes checked-out project code,
downloads dependencies, removes files, or changes permissions on source files.

## Local installation

Review the installer, scanner, rules and security workflow first, then run:

```powershell
python scripts/install_security_guard.py --install
```

This installs reviewed snapshots in the repository's private Git directory
and sets a repository-local hooks path. It leaves the previous global hook
installation unchanged and records its path in `securityGuard.previousHooksPath`.
Snapshots are outside the tracked checkout so a pulled change cannot silently
replace the code that Git executes. Policy/control changes are blocked until
explicitly reviewed and reinstalled. Hooks are read-only after checkout/merge;
they report suspicious files rather than deleting developer files.

The initial installation replaces this repository's effective hooks with the
new guard. Other repositories continue to use the existing global hooks.

Manual checks, without Gradle:

```powershell
python scripts/security_guard.py --staged
python scripts/security_guard.py --range origin/main HEAD
python scripts/security_guard.py --revision HEAD
python -m unittest discover -s scripts/tests -p test_security_guard.py
```

Missing commits, malformed input, failed inspection and changed pinned
artifacts fail closed. Fetch missing commits and inspect the results; do not
disable hooks or use force pushes to avoid a finding.

## CI and GitHub protection

The `security-guard` job loads scanner code and policy from the trusted base
commit before examining incoming commits. It has read-only repository
permissions, does not persist checkout credentials, and pins its checkout
action to a full commit SHA. Security-control files have CODEOWNERS entries.

`config/github-security-ruleset.json` is an admin-installable GitHub ruleset
requiring the security check and an approving code-owner review before merging,
and preventing deletion/force-push of the default branch. The JSON file itself
does **not** enable server-side branch protection. Enabling it changes the
current direct-to-main workflow to reviewed pull requests and requires
repository administrator access. After deciding to enable that workflow:

```powershell
gh api --method POST repos/Opeoluwa-Muritala/Vent/rulesets --input config/github-security-ruleset.json
```

The local guard and CI are defense in depth, not antivirus or proof that all
malware is absent. A privileged local process can modify Git's private files;
administrative review, protected branches and endpoint protection remain
necessary for that threat model.

The command-execution rules follow
[OWASP's command-injection prevention guidance](https://cheatsheetseries.owasp.org/cheatsheets/OS_Command_Injection_Defense_Cheat_Sheet.html).
The CI trust boundary and pinned action follow
[GitHub's secure-use guidance](https://docs.github.com/en/actions/reference/security/secure-use).
