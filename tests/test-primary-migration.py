#!/usr/bin/env python3
# The real migration is now system-owned; this compatibility entry point
# runs the Android-side routing fixture. The system repo owns migration tests.
from pathlib import Path
import runpy
runpy.run_path(str(Path(__file__).with_name('test-runtime-account-routing.py')), run_name='__main__')
