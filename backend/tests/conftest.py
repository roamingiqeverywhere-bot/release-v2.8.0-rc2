import sys
import os

# Ensure repository root is on sys.path for pytest and unittest collection
repo_root = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
if repo_root not in sys.path:
    sys.path.insert(0, repo_root)

# Create data directory if it doesn't exist to prevent import-time file connection issues
os.makedirs(os.path.join(repo_root, "data"), exist_ok=True)
