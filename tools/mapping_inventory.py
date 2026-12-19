#!/usr/bin/env python3
"""Resolve recovered 1.21.11 intermediary identifiers to Mojang's 1.21.11 names.

This produces a baseline inventory only. It does not assert that any symbol or
API is compatible with Minecraft 26.3.
"""
from __future__ import annotations

import argparse
import csv
import re
from collections import Counter, defaultdict
from pathlib import Path

TOKEN = re.compile(r"\b(class|method|field)_(\d+)\b")
CLASS_LINE = re.compile(r"^(\S+)\s+->\s+(\S+):$")
METHOD_LINE = re.compile(r"^(.+?)\s+([^\s(]+)\((.*)\)$")
FIELD_LINE = re.compile(r"^(.+?)\s+([^\s]+)$")


def read_tiny(path: Path):
    classes = {}
    members = {"method": defaultdict(list), "field": defaultdict(list)}
    with path.open(encoding="utf-8") as stream:
        header = stream.readline().rstrip("\n").split("\t")
        if len(header) < 3 or header[0] != "v1" or header[1:3] != ["official", "intermediary"]:
            raise ValueError(f"Expected Tiny v1 official->intermediary mapping header, got {header!r}")
        for raw in stream:
            parts = raw.rstrip("\n").split("\t")
            if not parts:
                continue
            if parts[0] == "CLASS" and len(parts) >= 3:
                official, intermediary = parts[1], parts[2]
                match = re.search(r"\bclass_(\d+)$", intermediary)
                if match:
                    classes[match.group(0)] = official
            elif parts[0] in ("METHOD", "FIELD") and len(parts) >= 5:
                kind = "method" if parts[0] == "METHOD" else "field"
                owner, descriptor, official_name, intermediary_name = parts[1:5]
                if re.fullmatch(rf"{kind}_\d+", intermediary_name):
                    members[kind][intermediary_name].append((owner, official_name, descriptor))
    return classes, members


def internal_name(name: str):
    return name.replace(".", "/")


def type_descriptor(type_name: str, named_to_obfuscated: dict[str, str]):
    type_name = type_name.strip()
    dimensions = 0
    while type_name.endswith("[]"):
        dimensions += 1
        type_name = type_name[:-2].strip()
    primitives = {
        "void": "V", "boolean": "Z", "byte": "B", "char": "C",
        "short": "S", "int": "I", "long": "J", "float": "F", "double": "D",
    }
    if type_name in primitives:
        base = primitives[type_name]
    else:
        obfuscated = named_to_obfuscated.get(type_name, type_name)
        base = "L" + internal_name(obfuscated) + ";"
    return "[" * dimensions + base


def read_mojang(path: Path):
    obfuscated_to_named = {}
    member_names = {"method": defaultdict(set), "field": defaultdict(set)}
    current_owner = None
    with path.open(encoding="utf-8") as stream:
        for raw in stream:
            if not raw.strip() or raw.lstrip().startswith("#"):
                continue
            if not raw[0].isspace():
                match = CLASS_LINE.match(raw.rstrip("\n"))
                if match:
                    named, obfuscated = match.groups()
                    current_owner = internal_name(obfuscated)
                    obfuscated_to_named[current_owner] = named
                else:
                    current_owner = None
                continue
            if current_owner is None or " -> " not in raw:
                continue
            left, obfuscated_member = raw.strip().rsplit(" -> ", 1)
            left = re.sub(r"^\d+:\d+:", "", left)
            if "(" in left and left.endswith(")"):
                match = METHOD_LINE.match(left)
                if match:
                    return_type, named_member, parameter_text = match.groups()
                    parameters = [] if not parameter_text.strip() else [
                        value.strip() for value in parameter_text.split(",")
                    ]
                    named_to_obfuscated = {
                        name: obf for obf, name in obfuscated_to_named.items()
                    }
                    descriptor = "(" + "".join(
                        type_descriptor(value, named_to_obfuscated) for value in parameters
                    ) + ")" + type_descriptor(return_type, named_to_obfuscated)
                    member_names["method"][(current_owner, obfuscated_member, descriptor)].add(named_member)
            else:
                match = FIELD_LINE.match(left)
                if match:
                    field_type, named_member = match.groups()
                    named_to_obfuscated = {
                        name: obf for obf, name in obfuscated_to_named.items()
                    }
                    descriptor = type_descriptor(field_type, named_to_obfuscated)
                    member_names["field"][(current_owner, obfuscated_member, descriptor)].add(named_member)
    return obfuscated_to_named, member_names


def scan_sources(source_dir: Path):
    counts = {kind: Counter() for kind in ("class", "method", "field")}
    paths = {kind: defaultdict(set) for kind in ("class", "method", "field")}
    java_files = sorted(source_dir.rglob("*.java"))
    for path in java_files:
        try:
            source = path.read_text(encoding="utf-8")
        except UnicodeDecodeError:
            source = path.read_text(encoding="utf-8", errors="replace")
        for match in TOKEN.finditer(source):
            kind, number = match.groups()
            identifier = f"{kind}_{number}"
            counts[kind][identifier] += 1
            paths[kind][identifier].add(path.relative_to(source_dir).as_posix())
    return java_files, counts, paths


def build_rows(source_dir: Path, tiny_path: Path, mojang_path: Path):
    classes, tiny_members = read_tiny(tiny_path)
    obfuscated_to_named, member_names = read_mojang(mojang_path)
    java_files, counts, paths = scan_sources(source_dir)
    rows = []

    for identifier, occurrences in sorted(counts["class"].items()):
        obfuscated = classes.get(identifier)
        named = obfuscated_to_named.get(obfuscated) if obfuscated else None
        rows.append({
            "kind": "class", "identifier": identifier, "occurrences": occurrences,
            "java_files": len(paths["class"][identifier]),
            "status": "mapped" if named else "unresolved",
            "owner_named": "", "member_named": named or "",
            "official_owner": obfuscated or "", "official_member": "",
            "descriptor": "", "source_paths": ";".join(sorted(paths["class"][identifier])),
        })

    for kind in ("method", "field"):
        for identifier, occurrences in sorted(counts[kind].items()):
            candidates = set()
            descriptors = set()
            owners = set()
            for owner, official_member, descriptor in tiny_members[kind].get(identifier, []):
                owners.add(owner)
                descriptors.add(descriptor)
                names = member_names[kind].get((owner, official_member, descriptor), set())
                owner_named = obfuscated_to_named.get(owner)
                if owner_named is not None:
                    for name in names:
                        candidates.add((owner_named, name, owner, official_member))
            candidate_names = {item[1] for item in candidates}
            resolved_owners = {item[2] for item in candidates}
            status = "mapped" if len(candidate_names) == 1 and resolved_owners == owners else (
                "ambiguous" if len(candidate_names) > 1 else "unresolved"
            )
            rows.append({
                "kind": kind, "identifier": identifier, "occurrences": occurrences,
                "java_files": len(paths[kind][identifier]), "status": status,
                "owner_named": ";".join(sorted({item[0] for item in candidates})),
                "member_named": ";".join(sorted({item[1] for item in candidates})),
                "official_owner": ";".join(sorted(owners)),
                "official_member": ";".join(sorted({item[3] for item in candidates})),
                "descriptor": ";".join(sorted(descriptors)),
                "source_paths": ";".join(sorted(paths[kind][identifier])),
            })
    return java_files, rows


def write_outputs(source_dir: Path, tiny_path: Path, mojang_path: Path, output_dir: Path):
    java_files, rows = build_rows(source_dir, tiny_path, mojang_path)
    output_dir.mkdir(parents=True, exist_ok=True)
    csv_path = output_dir / "identifier-mapping.csv"
    fields = [
        "kind", "identifier", "occurrences", "java_files", "status",
        "owner_named", "member_named", "official_owner", "official_member",
        "descriptor", "source_paths",
    ]
    with csv_path.open("w", newline="", encoding="utf-8") as stream:
        writer = csv.DictWriter(stream, fieldnames=fields)
        writer.writeheader()
        writer.writerows(rows)

    totals = Counter(row["kind"] for row in rows)
    statuses = defaultdict(Counter)
    for row in rows:
        statuses[row["kind"]][row["status"]] += 1
    report = [
        "# Photonics 1.21.11 identifier mapping baseline",
        "",
        "> This report resolves the recovered 1.21.11 source identifiers only. It is not a 26.3 compatibility report.",
        "",
        f"- Java source files scanned: {len(java_files)}",
        f"- Intermediary mapping input: {tiny_path.name}",
        f"- Mojang mapping input: {mojang_path.name}",
        "- CSV: identifier-mapping.csv",
        "",
        "| Identifier family | Found in source | Mapped | Ambiguous | Unresolved |",
        "|---|---:|---:|---:|---:|",
    ]
    for kind in ("class", "method", "field"):
        s = statuses[kind]
        report.append(
            f"| {kind}_#### | {totals[kind]} | {s['mapped']} | {s['ambiguous']} | {s['unresolved']} |"
        )
    unresolved = [row for row in rows if row["status"] != "mapped"]
    report.extend(["", "## Unresolved or ambiguous identifiers", ""])
    if unresolved:
        report.extend([
            "| Kind | Identifier | Occurrences | Status | Owner / candidates |",
            "|---|---|---:|---|---|",
        ])
        for row in unresolved:
            owner = row["owner_named"] or row["official_owner"]
            report.append(
                f"| {row['kind']} | {row['identifier']} | {row['occurrences']} | {row['status']} | {owner} |"
            )
    else:
        report.append("All identifiers found in source resolved uniquely against the supplied 1.21.11 mapping inputs.")
    report.extend([
        "",
        "## Interpretation",
        "",
        "The intermediary-to-Mojang names are the 1.21.11 baseline. Minecraft 26.1+ ships unobfuscated Mojang-named code and does not use a 26.3 intermediary mapping set. Porting still requires manual comparison against the 26.3 classes, signatures, behavior, Fabric APIs, Iris, Sodium, and mixin injection points.",
        "",
        "The source scan is lexical: identifiers in comments or decompiler output may be counted. Use the CSV source paths and descriptors as a review index, not as proof that a method or field remains compatible.",
        "",
    ])
    report_path = output_dir / "MAPPING_BASELINE.md"
    report_path.write_text("\n".join(report), encoding="utf-8")
    return csv_path, report_path


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--source-dir", type=Path, required=True)
    parser.add_argument("--intermediary-tiny", type=Path, required=True)
    parser.add_argument("--mojang-mappings", type=Path, required=True)
    parser.add_argument("--output-dir", type=Path, required=True)
    args = parser.parse_args()
    csv_path, report_path = write_outputs(
        args.source_dir, args.intermediary_tiny, args.mojang_mappings, args.output_dir
    )
    print(f"Wrote {csv_path}")
    print(f"Wrote {report_path}")


if __name__ == "__main__":
    main()
