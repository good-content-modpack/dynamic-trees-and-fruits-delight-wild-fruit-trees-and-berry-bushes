"""Only synthetic data; never runs a retired native fixture or binds provider archives."""
from pathlib import Path
import subprocess
import sys
import unittest
from unittest.mock import patch


class RetiredValidatorBoundaryTest(unittest.TestCase):
    def test_optimized_direct_invocation_and_import_fail_closed(self):
        for name in ('check_growth_fixture_sdk', 'check_growth_v2', 'check_light_queue_proof', 'check_native_light_probe'):
            for suffix in ([name + '.py'], ['-c', 'import ' + name]):
                with self.subTest(validator=name, invocation=suffix):
                    proc = subprocess.run([sys.executable, '-B', '-O', *suffix], cwd=Path(__file__).resolve().parent,
                                          capture_output=True, text=True, timeout=15)
                    self.assertNotEqual(0, proc.returncode)
                    self.assertIn('requires Python without optimization', proc.stderr)

    def test_native_probe_classpath_uses_host_separator_even_with_drive_letters(self):
        import check_native_light_probe as probe
        for separator, paths in ((':', ('/tmp/classes', '/tmp/mixin.jar')),
                                 (';', (r'C:\JDK\classes', r'D:\SDK\mixin.jar'))):
            with self.subTest(pathsep=separator), patch.object(probe.os, 'pathsep', separator):
                self.assertEqual(separator.join(paths), probe.runtime_classpath(*paths))
                self.assertEqual(paths[0], probe.runtime_classpath(paths[0]))
