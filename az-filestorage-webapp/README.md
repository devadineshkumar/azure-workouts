# Azure Files web application

Spring Boot / Java 21 example for browsing an existing Azure file share, searching the current directory, uploading multiple files and downloading files. The dashboard requests share usage and quota from Azure Files. It uses a VM managed identity, not a storage account key.

For a low-cost learning setup, see [Create Azure Files for this project](AZURE-FILES-SETUP.md).

## Prerequisites

- Java 21, Maven 3.9+, an existing Azure Storage account and file share, and network access to the Azure Files HTTPS endpoint (including private endpoint/DNS configuration if applicable).
- An Azure VM with a system-assigned or user-assigned managed identity.
- Assign the managed identity **Storage File Data Privileged Contributor** at the narrowest practical share scope for file and directory operations. This is a powerful backup-intent role: it bypasses file/directory ACLs and can read, write, delete and change permissions. Anyone who signs into this app receives that identity's access through this app. Allow time for role propagation.
- The dashboard also calls Get Share Properties and Get Share Stats. These share-level OAuth operations require a recent Azure Files REST API and may require additional share-level permissions beyond file data permissions; if access is denied the dashboard displays an error while the file browser remains available. Consult [Azure Files OAuth authorization](https://learn.microsoft.com/en-us/azure/storage/files/authorize-oauth-rest) and [REST API permissions](https://learn.microsoft.com/en-us/rest/api/storageservices/authorize-with-azure-active-directory).

The local login is **not Microsoft Entra sign-in**. It does not identify a user's Entra tenant or give per-user Azure permissions. The managed identity belongs to the VM's tenant; all Azure requests use that identity. For user-specific tenant authorization, the application would need a separate Entra sign-in design.

## Linux environment variables

Copy this block into the Linux shell on the VM and replace the two required values:

```bash
# Required by the application.
export AZURE_STORAGE_ACCOUNT="replacewithstorageaccountname"
export AZURE_STORAGE_SHARE="replace-with-file-share-name"

# Optional: set only if using a user-assigned managed identity.
# export AZURE_MANAGED_IDENTITY_CLIENT_ID="replace-with-managed-identity-client-id"

# Optional: set only if using a different credentials file.
# export APP_CREDENTIALS_FILE="/secure/path/password"

# Optional: uncomment only when serving the app over HTTPS.
# export SERVER_SERVLET_SESSION_COOKIE_SECURE=true
```

`AZURE_STORAGE_ACCOUNT` is the account name, not its URL. The share must already exist. The app does not use a subscription ID, tenant ID, VM name, storage key, or connection string. It uses the managed identity attached to the VM. Set these variables in the same shell that starts the application; they do not automatically persist across sessions or apply to systemd services.

## Credentials and launch

Create a UTF-8 file named `password` in the home directory of the OS account running the application. Do not commit it. The example values below must be replaced with a unique, strong username and password. Values cannot start or end with whitespace or contain newlines.

```text
username:replace-with-username
password:replace-with-strong-password
```

The file contains plaintext credentials. Create it using a private editor, restrict its ownership and permissions (`chmod 600 "$HOME/password"` on Linux, or use your configured file path), protect backups, and rotate it by replacing the file. Do not put the password in an environment variable or shell history. The application reads it on each login. For production, prefer a secret manager and hashed credentials; this file format is intended for a learning example.

With the exports above still set, change to this project directory and start the application:

```bash
cd /path/to/azure-workouts/az-filestorage-webapp
mvn test
mvn spring-boot:run
```

Open `http://localhost:8080` on the VM. For remote use, terminate TLS at a trusted reverse proxy and set `SERVER_SERVLET_SESSION_COOKIE_SECURE=true` so the session cookie is HTTPS-only. Restrict network access and apply login rate limiting at the proxy; this demo has no built-in lockout. Do not expose plaintext HTTP login on a public network.

## Application logs

Log4j 2 writes logs to the console and to `az-filestorage.log` in the process working directory. In IntelliJ, set the run configuration's **Working directory** to this project directory to keep the log alongside the project. The app appends to the file and rotates it at 10 MB, retaining up to five compressed backups. The service account needs write permission in the working directory; configure an appropriate writable working directory when running on a VM. Logs may contain operational details and should be protected and not committed.

Each successful login creates a new session with a maximum lifetime of 15 minutes. Server-side inactivity expires the session after 10 minutes; the browser sends activity updates during interaction and signs out when idle. Expiry is enforced server-side on the next request even if JavaScript is unavailable. The password itself is reusable, not a one-time password. Signing out uses a CSRF-protected POST.

The browser opens directories and searches names in the current directory, not recursively. Uploads are limited to 100 MB each and 500 MB per request; each uploaded filename receives a UUID prefix to avoid overwriting existing files. If a batch fails, completed files remain and the message reports their count; incomplete files are removed where possible. Downloads are served as attachments. Usage reported by Azure may be delayed or rounded depending on the share/API.

## Tests and limitations

Run `mvn test`. Unit/web tests use mock storage and synthetic test credentials; they do not prove access to a real Azure share. To verify the end-to-end integration, deploy to a VM with the identity and role above, then upload, search, download and compare a test file. Check the server logs if an operation fails. Review the share's firewall, tenant, RBAC and API permissions for authorization errors.

This example has one shared local account, no malware scanning, no audit trail per Entra user, and no built-in rate limiting. Treat uploaded files as untrusted. Size limits and other Spring Boot properties can be configured through environment variables. No Azure resource or credential is created by the application.
