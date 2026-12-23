"""Fail CI if selection or discovery dropped a required suite."""
from pathlib import Path
import xml.etree.ElementTree as ET

required = {"RequestContractTest", "RegistryTest", "PilotTest", "FamilyTest", "PagingContractTest", "PageValidationTest", "PaginatorTest"}
total = 0
for path in Path("build/test-results/test").glob("TEST-*.xml"):
    suite = ET.parse(path).getroot()
    name = suite.attrib["name"].rsplit(".", 1)[-1]
    if name == "MangaParserTest":
        raise SystemExit("External checks were included in offline CI")
    if any(int(suite.attrib[key]) for key in ("errors", "failures")):
        raise SystemExit(f"Failed suite {name}")
    passed = int(suite.attrib["tests"]) - int(suite.attrib["skipped"])
    total += passed
    if passed:
        required.discard(name)
if required:
    raise SystemExit(f"No passing tests found for {sorted(required)}")
print(f"{total} offline tests passed")

# Check the shipped namespace, including the generated factory and KSP service registration.
from zipfile import ZipFile

with ZipFile("build/libs/zeravrix-cataloge-rs-1.0.0.jar") as jar:
    paths = set(jar.namelist())
    for name in ("MangaParserFactoryKt", "model/MangaParserSource", "util/CSSBackground"):
        if f"org/zeravrix/cataloge/rs/{name}.class" not in paths:
            raise SystemExit(f"Missing {name} in library")
    for name in paths:
        if not name.endswith(".class"):
            continue
        data = jar.read(name)
        if b"org/koitharu/" in data or b"org.koitharu." in data:
            raise SystemExit(f"Old package in {name}")
        if int.from_bytes(data[6:8], "big") > 52:
            raise SystemExit(f"Bytecode newer than Java 8 in {name}")
processor, = Path("zeravrix-cataloge-rs-ksp/build/libs").glob("*.jar")
with ZipFile(processor) as jar:
    service = "META-INF/services/com.google.devtools.ksp.processing.SymbolProcessorProvider"
    provider = jar.read(service).decode().strip()
    if provider != "org.zeravrix.cataloge.rs.ksp.ParserProcessorProvider":
        raise SystemExit("Unexpected KSP provider")
    jar.getinfo(provider.replace(".", "/") + ".class")
print("Verified Java 8 bytecode, generated classes and KSP provider")
