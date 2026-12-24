"""Fail CI if selection or discovery dropped a required suite."""
import argparse
from pathlib import Path
from zipfile import ZipFile
import csv
import xml.etree.ElementTree as ET

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("--publication", action="store_true", help="Also check Maven dependency scopes")
args = parser.parse_args()

required = {
    "RequestContractTest", "RegistryTest", "PilotTest", "FamilyTest", "PagingContractTest",
    "PageValidationTest", "PaginatorTest", "ArabicSourceTest", "RecoveryTest", "CatalogueRecoveryTest",
    "BatchRecoveryTest",
}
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

with Path("src/test/resources/registry.tsv").open(encoding="utf-8") as file:
    expected_keys = [row[0] for row in csv.reader(file, delimiter="\t")]
with Path("build/reports/adapter-handlers.tsv").open(encoding="utf-8") as file:
    report = list(csv.DictReader(file, delimiter="\t"))
if [row["Key"] for row in report] != expected_keys or len(set(expected_keys)) != len(expected_keys):
    raise SystemExit("Missing, repeated or reordered registry entries")
for row in report:
    if any(value in (None, "", "null") for value in row.values()):
        raise SystemExit(f"Incomplete handler mapping for {row['Key']}")
print(f"Verified handler mappings for {len(report)} source keys")

# Check the shipped namespace, including the generated factory and KSP service registration.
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

if args.publication:
    pom = ET.parse("build/publications/mavenJava/pom-default.xml")
    scopes = {
        (dep.findtext("{*}groupId"), dep.findtext("{*}artifactId")): dep.findtext("{*}scope", "compile")
        for dep in pom.findall("./{*}dependencies/{*}dependency")
    }
    for group, artifact, scope in (
        ("com.squareup.okhttp3", "okhttp-jvm", "compile"),
        ("org.jsoup", "jsoup", "compile"),
        ("io.github.neodix42", "tweetnacl-java-8", "runtime"),
        ("at.favre.lib", "hkdf", "runtime"),
    ):
        if scopes.get((group, artifact)) != scope:
            raise SystemExit(f"Expected {group}:{artifact} in Maven {scope} scope")
    print("Verified published reader dependencies")
