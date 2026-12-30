"""Protect the boundary between the public package and private device settings."""
import struct
from zipfile import ZipFile
from xml.etree import ElementTree

PAGE_16K = 16 * 1024


def load_alignments(elf):
    """Return p_align for every PT_LOAD segment in a 32/64-bit ELF image."""
    assert elf[:4] == b"\x7fELF"
    width = {1: 32, 2: 64}.get(elf[4])
    endian = {1: "<", 2: ">"}.get(elf[5])
    assert width and endian, "unsupported ELF class or byte order"
    if width == 64:
        phoff = struct.unpack_from(endian + "Q", elf, 32)[0]
        phentsize, phnum = struct.unpack_from(endian + "HH", elf, 54)
        fmt = endian + "IIQQQQQQ"
    else:
        phoff = struct.unpack_from(endian + "I", elf, 28)[0]
        phentsize, phnum = struct.unpack_from(endian + "HH", elf, 42)
        fmt = endian + "IIIIIIII"
    assert phentsize == struct.calcsize(fmt)
    alignments = []
    for index in range(phnum):
        fields = struct.unpack_from(fmt, elf, phoff + index * phentsize)
        if fields[0] == 1:  # PT_LOAD
            alignments.append(fields[-1])
    return alignments


# Samsung PhoneWindow needs a decor view before querying the bar controller.
with open("src/MainActivity.java", encoding="utf-8") as source:
    activity = source.read()
assert activity.index("setContentView(") < activity.index(".getInsetsController("), "install content before requesting system bars"

manifest = ElementTree.parse("AndroidManifest.xml").getroot()
a = "{http://schemas.android.com/apk/res/android}"
app = manifest.find("application")
assert manifest.get("package") == "io.github.krotname.splittimezone"
assert manifest.get(a+"versionName") == "2.3.2"
assert manifest.get(a+"versionCode") == "10"
assert {p.get(a+"name") for p in manifest.findall("uses-permission")} == {
    "android.permission." + s for s in ("ACCESS_NETWORK_STATE", "INTERNET", "FOREGROUND_SERVICE",
                                        "FOREGROUND_SERVICE_SPECIAL_USE", "POST_NOTIFICATIONS")}
service, = app.findall("service")
assert service.get(a+"exported") == "false" and service.get(a+"name") == ".WirelessService"
assert not app.findall("receiver") and not app.findall("provider") and not app.findall("activity-alias")
assert app.get(a+"debuggable", "false") == "false"
assert not service.findall("intent-filter")
screen, = app.findall("activity")
assert app.get(a+"resizeableActivity") == "true" and not screen.get(a+"screenOrientation")
assert screen.get(a+"windowSoftInputMode") == "adjustResize"
assert app.get(a+"allowBackup") == "false" and app.get(a+"usesCleartextTraffic") == "false"
assert app.get(a+"localeConfig") == "@xml/locales_config"
assert {item.get(a+"name") for item in ElementTree.parse("res/xml/locales_config.xml").getroot()} == {"ru","en"}
with ZipFile("build/SplitTimeZone-unsigned.apk") as apk:
    assert apk.testzip() is None
    jni = {f"lib/{abi}/lib{lib}.so" for abi in ("armeabi-v7a", "arm64-v8a", "x86", "x86_64")
           for lib in ("conscrypt_jni", "spake2")}
    notices = {f"assets/notices/{name}.txt" for name in
               ("Apache-2.0", "adb-bsd", "adb-mit", "GPL-3.0", "spake", "spake-c", "conscrypt",
                "conscrypt-license", "harmony", "netty", "bouncycastle", "sources")}
    assert len(set(apk.namelist())) == len(apk.namelist())
    assert set(apk.namelist()) == jni | notices | {
        "AndroidManifest.xml", "classes.dex", "res/drawable/icon.xml",
        "res/xml/locales_config.xml", "resources.arsc"
    }
    for library in sorted(jni):
        alignments = load_alignments(apk.read(library))
        assert alignments and all(a >= PAGE_16K and a % PAGE_16K == 0 for a in alignments), (
            library, "must have 16 KB-compatible ELF load segments", alignments)
    assert not any(name in apk.namelist() for name in ("assets/boot.sh", "assets/control.sh"))
    dex = apk.read("classes.dex")
    for marker in (b"Magisk", b"KernelSU", b"root-unavailable", b"@PIN@", b"boot.sh", b"control.sh"):
        assert marker not in dex, marker
    assert b"Emulation.setTimezoneOverride" in dex
    assert b"privacyAccepted" in dex and b"privacy.ru.md" in dex
print("Public package checks passed")
