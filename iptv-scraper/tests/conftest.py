import os
import tempfile

# never touch the real %APPDATA% settings while testing
os.environ["IPTV_DATA_DIR"] = tempfile.mkdtemp(prefix="iptv-test-")
os.environ["NO_PROXY"] = os.environ["no_proxy"] = "127.0.0.1,localhost"
