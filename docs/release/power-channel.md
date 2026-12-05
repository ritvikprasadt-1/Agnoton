# Power signing and update channel

Run **Build beta release candidates** with the owner-controlled Power signing key. The workflow verifies the signature and emits the APK hash, certificate fingerprint, version and expected Release URL in `beta.json` or `stable.json`. The APK uses the production Power package and the update channel is meant for owner-reviewed GitHub Releases.

GitHub makes manual dispatch available after this workflow reaches the default branch, currently `main`. Set the owner’s signing credentials as the four `AGNOTON_POWER_*` GitHub Actions secrets specified in the workflow. [Workflow](../../.github/workflows/beta-release.yml)

After release approval, publish the APK and its JSON with their original filenames at the tag named in the JSON. The Play AAB is a policy-review artifact. Complete Play App Signing and upload-key signing in the owner's release process. This workflow has read-only repository access.

Use the same signing key and a monotonically increasing version code for updates. Record the fingerprint of the first published release. Android checks signer continuity on install. The JSON also lets reviewers check the APK digest before sideloading. Test-signed CI previews use separate app IDs and storage.
