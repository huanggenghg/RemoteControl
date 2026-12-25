import importlib.util
from pathlib import Path
import unittest

MODULE_PATH = Path(__file__).resolve().parents[1] / "package_autoclick.py"
SPEC = importlib.util.spec_from_file_location("package_autoclick", MODULE_PATH)
MODULE = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(MODULE)

MANIFEST = '''<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    package="com.lumostech.autoclick" android:versionName="1.0.2" android:versionCode="3">
    <uses-permission android:name="android.permission.SCHEDULE_EXACT_ALARM"/>
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE_MEDIA_PROJECTION"/>
    <application android:allowBackup="false" android:fullBackupContent="false"
        android:dataExtractionRules="@xml/data_extraction_rules">
        <activity android:name="com.lumostech.autoclick.LocalInfoActivity" android:exported="false"/>
        <service android:name=".screenshot.MediaProjectionCaptureService"
            android:exported="false" android:foregroundServiceType="mediaProjection"/>
        <service android:name="com.lumostech.accessibilitycore.AccessibilityCoreService"
            android:permission="android.permission.BIND_ACCESSIBILITY_SERVICE">
            <meta-data android:name="android.accessibilityservice" android:resource="@xml/accessibility_config"/>
        </service>
    </application>
</manifest>'''
ACCESSIBILITY = '''<accessibility-service xmlns:android="http://schemas.android.com/apk/res/android"
    android:canPerformGestures="true" android:canTakeScreenshot="true"/>'''
EXTRACTION = "<data-extraction-rules>" + "".join(
    "<" + mode + ">" + "".join('<exclude domain="' + domain + '" path="."/>'
                               for domain in sorted(MODULE.BACKUP_DOMAINS)) + "</" + mode + ">"
    for mode in ("cloud-backup", "device-transfer")) + "</data-extraction-rules>"


class OfflineDistributionGuardTest(unittest.TestCase):
    def audit(self, manifest=MANIFEST, accessibility=ACCESSIBILITY, extraction=EXTRACTION):
        return MODULE.audit_manifest(manifest, accessibility, extraction)

    def test_offline_package_keeps_clicking_and_local_information(self):
        result = self.audit()
        self.assertFalse(result["network_access"])
        self.assertTrue(result["screenshot_capability"])
        self.assertEqual(result["version_name"], "1.0.2")
        self.assertEqual(result["version_code"], "3")

    def test_beta_requires_explicit_channel_and_its_own_permission(self):
        beta = MANIFEST.replace('package="com.lumostech.autoclick"', 'package="com.lumostech.autoclick.beta"')
        beta = beta.replace("</manifest>", '<uses-permission android:name="com.lumostech.autoclick.beta.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"/></manifest>')
        with self.assertRaisesRegex(ValueError, "application ID"):
            self.audit(beta)
        result = MODULE.audit_manifest(beta, ACCESSIBILITY, EXTRACTION, beta=True)
        self.assertEqual(result["application_id"], "com.lumostech.autoclick.beta")
        with self.assertRaisesRegex(ValueError, "Unexpected permissions"):
            MODULE.audit_manifest(beta.replace(".beta.DYNAMIC", ".DYNAMIC"), ACCESSIBILITY, EXTRACTION, beta=True)
        with self.assertRaisesRegex(ValueError, "application ID"):
            MODULE.audit_manifest(MANIFEST, ACCESSIBILITY, EXTRACTION, beta=True)

    def test_transitive_network_or_other_unexpected_permission_is_rejected(self):
        for tag in ("uses-permission", "uses-permission-sdk-23", "uses-permission-sdk-m"):
            for permission in ("INTERNET", "ACCESS_NETWORK_STATE", "CAMERA", "RECORD_AUDIO"):
                with self.subTest(tag=tag, permission=permission), self.assertRaisesRegex(ValueError, "Unexpected permissions"):
                    self.audit(MANIFEST.replace("</manifest>",
                        '<' + tag + ' android:name="android.permission.' + permission + '"/></manifest>'))

    def test_debug_and_test_packages_are_rejected(self):
        for flag in ("debuggable", "testOnly"):
            with self.subTest(flag=flag), self.assertRaises(ValueError):
                self.audit(MANIFEST.replace("<application ", '<application android:' + flag + '="true" '))

    def test_missing_screenshot_capability_is_rejected(self):
        with self.assertRaisesRegex(ValueError, "Screenshot capability"):
            self.audit(accessibility=ACCESSIBILITY.replace('canTakeScreenshot="true"', 'canTakeScreenshot="false"'))

    def test_requires_private_projection_service_and_permission(self):
        for invalid in (MANIFEST.replace('android:exported="false" android:foregroundServiceType', 'android:exported="true" android:foregroundServiceType'),
                        MANIFEST.replace("mediaProjection", "camera"), MANIFEST.replace("MediaProjectionCaptureService", "Other")):
            with self.assertRaisesRegex(ValueError, "Private mediaProjection"):
                self.audit(invalid)
        with self.assertRaisesRegex(ValueError, "foreground-service permission"):
            self.audit(MANIFEST.replace("FOREGROUND_SERVICE_MEDIA_PROJECTION", "FOREGROUND_SERVICE"))

    def test_legacy_backup_is_rejected(self):
        for field in ("allowBackup", "fullBackupContent"):
            with self.subTest(field=field), self.assertRaises(ValueError):
                self.audit(MANIFEST.replace(field + '="false"', field + '="true"'))

    def test_missing_cloud_or_transfer_exclusion_is_rejected(self):
        for mode in ("cloud-backup", "device-transfer"):
            with self.subTest(mode=mode), self.assertRaises(ValueError):
                self.audit(extraction=EXTRACTION.replace('<' + mode + '>', '<' + mode + '><include domain="file" path="."/>'))
        with self.assertRaisesRegex(ValueError, "Incomplete"):
            self.audit(extraction=EXTRACTION.replace('<exclude domain="file" path="."/>', ""))

    def test_public_information_activity_cannot_be_exported(self):
        with self.assertRaisesRegex(ValueError, "information activity"):
            self.audit(MANIFEST.replace('android:exported="false"', 'android:exported="true"'))

    def test_accessibility_service_requires_system_binding_permission(self):
        with self.assertRaisesRegex(ValueError, "system permission"):
            self.audit(MANIFEST.replace('android:permission="android.permission.BIND_ACCESSIBILITY_SERVICE"', ""))

    def test_local_graphics_library_is_allowed_but_communication_sdk_is_rejected(self):
        graphics = "lib/arm64-v8a/libandroidx.graphics.path.so"
        self.assertEqual(MODULE.audit_native_libraries([graphics, "classes.dex"]), [graphics])
        with self.assertRaisesRegex(ValueError, "Unexpected native SDK"):
            MODULE.audit_native_libraries([graphics, "lib/arm64-v8a/libzegoexpress.so"])

    def test_shortened_apk_paths_are_resolved_from_actual_resource_table(self):
        references, paths = MODULE.resource_map('''
    resource 0x7f140000 xml/accessibility_config
      () (file) res/az.xml type=XML
    resource 0x7f100000 raw/privacy_policy
      () (file) res/Oo.txt
''')
        self.assertEqual(references["@ref/0x7f140000"], "@xml/accessibility_config")
        self.assertEqual(paths["raw/privacy_policy"], "res/Oo.txt")

    def test_compiled_policy_preserves_false_and_android_namespace(self):
        xml = MODULE.tree_xml('''N: android=http://schemas.android.com/apk/res/android
  E: accessibility-service (line=1)
    A: http://schemas.android.com/apk/res/android:canTakeScreenshot(0x0101060f)=false
    A: http://schemas.android.com/apk/res/android:canPerformGestures(0x0101050d)=true
''')
        root = MODULE.ET.fromstring(xml)
        self.assertEqual(root.get(MODULE.A + "canTakeScreenshot"), "false")
        self.assertEqual(root.get(MODULE.A + "canPerformGestures"), "true")

    def test_binary_manifest_resolves_references_and_exact_projection_type(self):
        dump = '''E: manifest (line=1)
  E: application (line=2)
    A: android:dataExtractionRules(0x0101063e)=@0x7f140001
    E: service (line=3)
      A: android:foregroundServiceType(0x01010599)=0x00000020
'''
        references = {"@ref/0x7f140001": "@xml/data_extraction_rules"}
        app = MODULE.ET.fromstring(MODULE.compiled_manifest(dump, references)).find("application")
        self.assertEqual(app.get(MODULE.A + "dataExtractionRules"), "@xml/data_extraction_rules")
        self.assertEqual(app.find("service").get(MODULE.A + "foregroundServiceType"), "mediaProjection")
        other = MODULE.compiled_manifest(dump.replace("0x00000020", "0x00000021"), references)
        self.assertNotIn("mediaProjection", other)


if __name__ == "__main__":
    unittest.main()
