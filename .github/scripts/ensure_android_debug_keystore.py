import base64
import hashlib
import json
import os
import subprocess
import urllib.error
import urllib.request
from pathlib import Path
from urllib.parse import quote

from nacl.public import PublicKey, SealedBox
from nacl.secret import SecretBox

API_ROOT = "https://api.github.com"
SECRET_NAME = "STARLING_DEBUG_KEYSTORE_BASE64"
ALIAS = "horizon-debug"
PASSWORD = "android"
ARTIFACT_NAME = "starling-debug-keystore.enc"


def api_request(method, path, token, payload=None, allow_not_found=False):
    headers = {
        "Accept": "application/vnd.github+json",
        "Authorization": f"Bearer {token}",
        "X-GitHub-Api-Version": "2022-11-28",
        "User-Agent": "starling-extras-android-keystore-bootstrap",
    }
    data = None if payload is None else json.dumps(payload).encode("utf-8")
    if data is not None:
        headers["Content-Type"] = "application/json"
    req = urllib.request.Request(API_ROOT + path, data=data, headers=headers, method=method)
    try:
        with urllib.request.urlopen(req, timeout=30) as response:
            body = response.read()
            return json.loads(body.decode("utf-8")) if body else None
    except urllib.error.HTTPError as error:
        body = error.read().decode("utf-8", errors="replace")
        if error.code == 404 and allow_not_found:
            return None
        raise RuntimeError(f"GitHub API {method} {path} failed with HTTP {error.code}: {body}") from error
    except urllib.error.URLError as error:
        raise RuntimeError(f"GitHub API request failed: {error.reason}") from error


def write_output(name, value):
    output = os.environ.get("GITHUB_OUTPUT")
    if not output:
        raise RuntimeError("GITHUB_OUTPUT is not available")
    with open(output, "a", encoding="utf-8") as stream:
        stream.write(f"{name}={value}\n")


def main():
    token = os.environ.get("REPO_TOKEN", "").strip()
    repository = os.environ.get("GITHUB_REPOSITORY", "").strip()
    runner_temp = Path(os.environ.get("RUNNER_TEMP", ".")).resolve()
    if not token:
        raise RuntimeError("Add the repository Actions secret REPO_TOKEN before running this workflow")
    if not repository or "/" not in repository:
        raise RuntimeError("GITHUB_REPOSITORY is missing or invalid")

    owner, name = repository.split("/", 1)
    owner = quote(owner, safe="")
    name = quote(name, safe="")
    secret_path = f"/repos/{owner}/{name}/actions/secrets/{SECRET_NAME}"
    existing = api_request("GET", secret_path, token, allow_not_found=True)
    if existing is not None:
        write_output("generated", "false")
        print(f"{SECRET_NAME} already exists; keeping the existing signing identity.")
        return

    runner_temp.mkdir(parents=True, exist_ok=True)
    keystore_path = runner_temp / "starling-debug.keystore"
    artifact_path = runner_temp / ARTIFACT_NAME
    keystore_path.unlink(missing_ok=True)
    artifact_path.unlink(missing_ok=True)

    command = [
        "keytool",
        "-genkeypair",
        "-noprompt",
        "-keystore",
        str(keystore_path),
        "-storepass",
        PASSWORD,
        "-keypass",
        PASSWORD,
        "-alias",
        ALIAS,
        "-keyalg",
        "RSA",
        "-keysize",
        "2048",
        "-validity",
        "10000",
        "-dname",
        "CN=Starling Extras Debug",
    ]
    result = subprocess.run(command, text=True, capture_output=True)
    if result.returncode != 0:
        raise RuntimeError(f"keytool could not create the debug keystore: {result.stderr.strip()}")

    try:
        keystore_bytes = keystore_path.read_bytes()
        secret_value = base64.b64encode(keystore_bytes).decode("ascii")
        public_key = api_request("GET", f"/repos/{owner}/{name}/actions/secrets/public-key", token)
        public_key_bytes = base64.b64decode(public_key["key"], validate=True)
        encrypted_secret = SealedBox(PublicKey(public_key_bytes)).encrypt(secret_value.encode("utf-8"))
        api_request(
            "PUT",
            secret_path,
            token,
            {
                "encrypted_value": base64.b64encode(encrypted_secret).decode("ascii"),
                "key_id": public_key["key_id"],
            },
        )
        artifact_key = hashlib.sha256(b"starling-extras-debug-keystore-v1\0" + token.encode("utf-8")).digest()
        artifact_path.write_bytes(SecretBox(artifact_key).encrypt(keystore_bytes))
        artifact_path.chmod(0o600)
        write_output("generated", "true")
        print(f"Created and saved {SECRET_NAME}; the encrypted one-run key artifact is ready.")
    finally:
        keystore_path.unlink(missing_ok=True)


if __name__ == "__main__":
    try:
        main()
    except Exception as error:
        raise SystemExit(str(error)) from error
