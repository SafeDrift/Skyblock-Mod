"""Owner-only development credentials. Public profile requests never use this store."""
import hmac
import os
import re
import stat
import tempfile
import threading
import time
from pathlib import Path

OWNER_NAME = "SafeDrift"
TOKEN_PATTERN = re.compile(r"[A-Za-z0-9_-]{32,128}")
KEY_PATTERN = re.compile(r"[A-Za-z0-9_-]{16,128}")

class DevelopmentError(Exception):
    def __init__(self, code, status):
        self.code, self.status = code, status
        super().__init__(code)

class KeyRejected(Exception):
    pass

class DevelopmentStore:
    def __init__(self, token="", key_file=""):
        self.token = token if TOKEN_PATTERN.fullmatch(token) else ""
        self.path = Path(key_file) if key_file and Path(key_file).is_absolute() else None
        self.lock = threading.RLock()
        self.key = None
        self.state = "key_required"
        self.cache = None
        self.due = 0
        if self.enabled:
            # Refuse an insecure, shared, or symlinked secret directory.
            parent = self.path.parent
            try:
                s = parent.stat()
                if parent.is_symlink() or not stat.S_ISDIR(s.st_mode) or s.st_uid != os.getuid() or s.st_mode & 0o077:
                    raise OSError("private directory required")
                if self.path.exists() or self.path.is_symlink():
                    st = self.path.lstat()
                    if not stat.S_ISREG(st.st_mode) or st.st_uid != os.getuid() or st.st_mode & 0o077:
                        raise OSError("private regular file required")
                    if st.st_size > 256:
                        raise OSError("invalid credential file")
                    value = self.path.read_text().strip()
                    if not KEY_PATTERN.fullmatch(value):
                        raise OSError("invalid credential file")
                    self.key, self.state = value, "key_saved"
            except OSError:
                self.token = ""
                self.key = None
                self.path = None

    @property
    def enabled(self):
        return bool(self.token and self.path)

    def authorized(self, authorization):
        if not self.enabled or not isinstance(authorization, str) or len(authorization) > 140:
            return False
        # Never authorize by the caller's claimed Minecraft IGN.
        return hmac.compare_digest(authorization.encode(), ("Bearer " + self.token).encode())

    def status(self):
        with self.lock:
            return {"code": self.state}

    def _write(self, key):
        fd, name = tempfile.mkstemp(prefix=".development-", dir=self.path.parent)
        try:
            with os.fdopen(fd, "w") as out:
                os.fchmod(out.fileno(), 0o600)
                out.write(key + "\n")
                out.flush()
                os.fsync(out.fileno())
            os.replace(name, self.path)
        finally:
            if os.path.exists(name):
                os.unlink(name)

    def submit(self, candidate, fetch):
        if not isinstance(candidate, str) or not KEY_PATTERN.fullmatch(candidate):
            raise DevelopmentError("invalid_key_format", 400)
        with self.lock:
            now = time.monotonic()
            if now < self.due:
                raise DevelopmentError("wait_before_retry", 429)
            self.due = now + 10
            try:
                result = fetch(candidate)
            except KeyRejected:
                # An invalid replacement must never overwrite a valid existing key.
                raise DevelopmentError("key_rejected", 409)
            try:
                self._write(candidate)
            except OSError:
                raise DevelopmentError("key_store_unavailable", 503)
            self.key, self.state = candidate, "key_valid"
            self.cache = (time.monotonic(), result) if result is not None else None
            return {"code": self.state}

    def profile(self, fetch):
        with self.lock:
            if not self.key:
                raise DevelopmentError(self.state, 409)
            now = time.monotonic()
            if self.cache and now - self.cache[0] < 180:
                return self.cache[1]
            if now < self.due:
                raise DevelopmentError("wait_before_retry", 429)
            self.due = now + 60
            try:
                result = fetch(self.key)
            except KeyRejected:
                self.key, self.cache, self.state = None, None, "key_rejected"
                # Do not repeatedly call Hypixel with a confirmed rejected development key.
                try:
                    self.path.unlink(missing_ok=True)
                except OSError:
                    pass
                self.due = time.monotonic() + 10
                raise DevelopmentError("key_rejected", 409)
            self.state = "key_valid"
            if result is None:
                raise DevelopmentError("selected_profile_unavailable", 503)
            self.cache = (time.monotonic(), result)
            return result
