import tempfile
import unittest
from pathlib import Path

from clients import rust, swift, web
from scripts.libraries import migrate


class RulesTest(unittest.TestCase):
    def setUp(self):
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.root = Path(directory.name)

    def write(self, path, body):
        file = self.root / path
        file.parent.mkdir(parents=True, exist_ok=True)
        file.write_text(body)

    def test_web_transport_boundary(self):
        self.write("src/emr/clinic_pb.ts", "")
        self.write("src/emr/clinicRpc.ts", 'import "@connectrpc/connect-web";')
        self.assertFalse(web.check(self.root))
        self.write("src/other.tsx", 'import "@connectrpc/connect-web";')
        self.assertTrue(web.check(self.root))

    def test_library_must_not_import_swift_app(self):
        self.write("Sources/FHIRKit/Record.swift", "import Foundation")
        self.write("Sources/App/main.swift", "import FHIRKit")
        self.assertFalse(swift.check(self.root))
        self.write("Sources/FHIRKit/Record.swift", "import App")
        self.assertTrue(swift.check(self.root))

    def test_ffi_is_an_adapter(self):
        self.write("src/lib.rs", "pub mod ffi;")
        self.assertFalse(rust.check(self.root))
        self.write("src/render.rs", "use crate::ffi::example;")
        self.assertTrue(rust.check(self.root))

    def test_reject_unrecognized_build(self):
        with self.assertRaises(ValueError):
            migrate('plugins { java }')

    def test_catalog_migration_is_idempotent(self):
        original = '''plugins {
    kotlin("jvm") version "2.5.0"
    id("org.jlleitschuh.gradle.ktlint") version "15.0.1"
}
group = "us.myong.openhealth"
version = "0.1.0-SNAPSHOT"
kotlin {
    jvmToolchain(25)
    explicitApi()
}
dependencies {
    testImplementation("io.kotest:kotest-runner-junit5:6.3.0")
    testImplementation("io.kotest:kotest-assertions-core:6.3.0")
}
'''
        result = migrate(original)
        self.assertEqual(result, migrate(result))
        self.assertIn("libs.bundles.kotest", result)

    def test_kmp_child_keeps_coordinates_and_avoids_long_chain(self):
        source = 'kotlin {\n    jvmToolchain(25)\n    api("io.ktor:ktor-client-core:3.6.3")\n}'
        result = migrate(source, child=True)
        self.assertEqual(result, migrate(result, child=True))
        self.assertIn("group = rootProject.group", result)
        self.assertIn("version = rootProject.version", result)
        self.assertIn("api(libs.ktorClientCore)", result)
        self.assertNotIn(".get().toInt()", result)

    def test_same_artifact_different_major_versions_are_distinct(self):
        source = 'api("org.hibernate.orm:hibernate-core:6.6.53.Final")\napi("org.hibernate.orm:hibernate-core:7.4.18.Final")'
        self.assertEqual(migrate(source, child=True), "api(libs.hibernateCore6)\napi(libs.hibernateCore7)")
