import hashlib
import os
import sys
from pathlib import Path

from nacl.exceptions import CryptoError
from nacl.secret import SecretBox


def main():
    if len(sys.argv) != 3:
        raise SystemExit("usage: decrypt_android_debug_keystore.py ENCRYPTED_FILE OUTPUT_KEYSTORE")
    token = os.environ.get("REPO_TOKEN", "").strip()
    if not token:
        raise SystemExit("REPO_TOKEN is required to decrypt the one-run keystore artifact")
    encrypted_path = Path(sys.argv[1])
    output_path = Path(sys.argv[2])
    artifact_key = hashlib.sha256(b"starling-extras-debug-keystore-v1\0" + token.encode("utf-8")).digest()
    try:
        keystore_bytes = SecretBox(artifact_key).decrypt(encrypted_path.read_bytes())
    except CryptoError as error:
        raise SystemExit("Could not decrypt the keystore artifact; check that REPO_TOKEN did not change during the run") from error
    output_path.parent.mkdir(parents=True, exist_ok=True)
    output_path.write_bytes(keystore_bytes)
    output_path.chmod(0o600)
    print("Restored the generated debug signing key for this workflow run.")


if __name__ == "__main__":
    main()
