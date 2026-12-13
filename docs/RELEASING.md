# Releasing to Maven Central

The prepared workflow stages signed artifacts on Maven Central after a release
tag is pushed. It does **not** publish them automatically: a maintainer must
review and publish the validated deployment in the Central Portal. Maven
Central is recommended for public Java libraries because consumers do not
need a custom repository or GitHub credentials.

The release contains `dev.drizzql:drizzql-parent`, `drizzql-core`,
`drizzql-spring-boot-starter`, and `drizzql-kit`. Tests, demos, and benchmarks
are not published. This workflow does not create a GitHub Release or publish
snapshots.

## Required one-time setup

The repository includes the [MIT License](../LICENSE) and matching Maven
metadata. The release check requires both the license file and POM entry.

1. Sign in to the [Central Portal](https://central.sonatype.com/) and
   [verify the `dev.drizzql` namespace](https://central.sonatype.org/register/namespace/).
   This normally requires control of `drizzql.dev` and a DNS TXT record. If you
   cannot verify it, decide on a different group ID before your first release;
   changing coordinates affects consumers and is not automated here.
2. Generate a [Central Portal user token](https://central.sonatype.org/publish/generate-portal-token/).
   Store its username and password as GitHub Actions environment secrets
   `CENTRAL_USERNAME` and `CENTRAL_PASSWORD`. These are token values, not the
   portal login password.
3. Create a passphrase-protected GPG signing key and publish its **public** key
   to a keyserver, as described in the
   [Central signing guide](https://central.sonatype.org/publish/requirements/gpg/).
   Export the private key locally with
   `gpg --armor --export-secret-keys YOUR_KEY_ID`; store the complete armored
   output as the GitHub Actions environment secret `MAVEN_GPG_PRIVATE_KEY`.
   Store its passphrase as `MAVEN_GPG_PASSPHRASE`. Never commit either value or
   post them in an issue, log, or chat. Verify that the public key is
   discoverable before releasing.
4. In GitHub repository settings, create the **`maven-central`** environment.
   Add the four secrets above to that environment. Configure required
   reviewers and deployment tag restrictions if available for your repository;
   merely naming the environment in the workflow does not enable approval.
   Restrict creation and updates of `v*` tags to release maintainers. Protect
   the branch containing the release workflow, because a tag runs the workflow
   from the tagged commit.

The workflow uses Sonatype's Central Publishing Maven plugin and the GPG,
source, and Javadoc plugins only under the `central-release` profile.
The Portal computes checksums; `autoPublish` is disabled.

## Prepare and stage a release

1. Ensure the license and namespace prerequisites are complete. Pick an unused
   version, for example `0.1.0` or `0.1.0-rc.1`. Central releases are
   immutable: a published version cannot be replaced.
2. On the release branch, update all reactor POM versions and parent references:

   ```bash
   ./mvnw --batch-mode org.codehaus.mojo:versions-maven-plugin:2.18.0:set \
     -DnewVersion=0.1.0 -DgenerateBackupPoms=false
   ```

   Review the resulting changes. The workflow accepts `vMAJOR.MINOR.PATCH`
   and `-alpha.N`, `-beta.N`, or `-rc.N` suffixes; the tag without `v` must
   exactly match the root and published module versions.
3. Commit the release version, then create and push the tag:

   ```bash
   git tag -a v0.1.0 -m "Release v0.1.0"
   git push origin v0.1.0
   ```

   Push the release branch as well according to your normal review policy.
   The tag must point to the intended committed release version.
4. Watch **Stage Maven Central release** in GitHub Actions. Its verification
   job checks the tag and license, runs the compatibility suite with PostgreSQL
   and MySQL containers, and builds the quickstart against the release version.
   The staging job waits for any configured environment approval, then uploads
   the parent and three public modules. A failed Docker check or test blocks
   staging; no database suite is silently skipped.
5. In the [Central deployments page](https://central.sonatype.com/publishing/deployments),
   inspect the validated deployment, its coordinates, metadata, signatures and
   artifacts. Publish it explicitly there. A successful Actions run means the
   deployment was validated, **not** that it is already published.
6. Confirm the components appear on Maven Central and resolve in a clean
   consumer project. Return the reactor to the next `-SNAPSHOT` version on the
   development branch in a separate reviewed commit.

If staging fails, inspect the Actions log and Central deployment status before
retrying. Do not blindly rerun after an uncertain upload: it may have created
a pending deployment. Drop an unwanted unpublished deployment in the Portal
before retrying as appropriate. Never retag a published version.

## References

- [Central Maven plugin](https://central.sonatype.org/publish/publish-portal-maven/)
- [Central publishing requirements](https://central.sonatype.org/publish/requirements/)
- [GitHub deployment environments](https://docs.github.com/actions/how-tos/deploy/configure-and-manage-deployments/manage-environments)
