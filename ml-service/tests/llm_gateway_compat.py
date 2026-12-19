import importlib.util
from pathlib import Path

_mod_path = Path(__file__).resolve().parents[2] / "llm-gateway" / "pii_redactor.py"
_spec = importlib.util.spec_from_file_location("pii_redactor", _mod_path)
_mod = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(_mod)
redact_pii = _mod.redact_pii
