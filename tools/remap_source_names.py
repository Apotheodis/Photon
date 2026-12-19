#!/usr/bin/env python3
"""Create a named 1.21.11 source candidate from recovered intermediary Java.

This is a source-name conversion aid, not a 26.3 API port. It does not alter
runtime resources or claim that the transformed sources compile on 26.3.
"""
from __future__ import annotations

import argparse
import csv
import re
from collections import Counter
from pathlib import Path

TOKEN = re.compile(r"\b(class|method|field)_(\d+)\b")
IMPORT = re.compile(r"^\s*import\s+(static\s+)?([^;]+);\s*$")
JAVA_IMPORT = re.compile(r"^\s*import\s+(?:static\s+)?([\w.$]+);\s*$", re.MULTILINE)


def read_mappings(path: Path):
    mappings = {"class": {}, "method": {}, "field": {}}
    with path.open(newline="", encoding="utf-8") as stream:
        for row in csv.DictReader(stream):
            if row.get("status") != "mapped":
                continue
            kind = row.get("kind")
            identifier = row.get("identifier")
            name = row.get("member_named")
            if kind in mappings and identifier and name:
                mappings[kind][identifier] = name
    return mappings


def java_name(name: str):
    return name.replace("$", ".")


def simple_name(name: str):
    return java_name(name).rsplit(".", 1)[-1]


def transform_text(source: str, mappings):
    class_ids = sorted(set(re.findall(r"\bclass_\d+\b", source)))
    method_ids = sorted(set(re.findall(r"\bmethod_\d+\b", source)))
    field_ids = sorted(set(re.findall(r"\bfield_\d+\b", source)))

    class_replacements = {}
    imports_to_add = set()
    static_imports_to_add = set()
    removed_import_lines = set()

    existing_non_mapping_imports = []
    for line in source.splitlines():
        match = IMPORT.match(line)
        if not match:
            continue
        is_static, import_target = match.groups()
        ids = TOKEN.findall(import_target)
        if not ids:
            existing_non_mapping_imports.append(import_target)
            continue
        class_refs = re.findall(r"\bclass_\d+\b", import_target)
        member_refs = re.findall(r"\b(?:method|field)_\d+\b", import_target)
        if is_static and class_refs and member_refs:
            owner_id = class_refs[-1]
            member_id = member_refs[-1]
            owner = mappings["class"].get(owner_id)
            member = mappings["method"].get(member_id) or mappings["field"].get(member_id)
            if owner and member:
                static_imports_to_add.add(f"import static {java_name(owner)}.{member};")
        elif class_refs:
            imported_class = mappings["class"].get(class_refs[-1])
            if imported_class:
                imports_to_add.add(java_name(imported_class))
        removed_import_lines.add(line)

    existing_simple_names = {
        import_name.rsplit(".", 1)[-1]
        for import_name in existing_non_mapping_imports
        if not import_name.endswith(".*")
    }
    mapped_names = {
        identifier: java_name(mappings["class"][identifier])
        for identifier in class_ids if identifier in mappings["class"]
    }
    simple_to_full = {}
    for identifier, full_name in mapped_names.items():
        simple_to_full.setdefault(simple_name(full_name), set()).add(full_name)

    declared_names = set(re.findall(
        r"\b(?:class|interface|enum|record)\s+([A-Za-z_$][\w$]*)", source
    ))
    for identifier, full_name in mapped_names.items():
        simple = simple_name(full_name)
        collisions = (
            len(simple_to_full[simple]) > 1
            or (simple in existing_simple_names and full_name not in existing_non_mapping_imports)
            or simple in declared_names
        )
        if collisions:
            class_replacements[identifier] = full_name
        else:
            class_replacements[identifier] = simple
            if not full_name.startswith("java.lang.") and full_name not in existing_non_mapping_imports:
                imports_to_add.add(full_name)

    # Remove old intermediary imports before replacing tokens in code.
    lines = [line for line in source.splitlines() if line not in removed_import_lines]
    transformed = "\n".join(lines) + ("\n" if source.endswith("\n") else "")

    # Rewrite JVM descriptors before the general class-token pass.
    for identifier, full_name in mapped_names.items():
        internal = full_name.replace(".", "/")
        transformed = re.sub(
            rf"L[^;\"'\s]*\b{re.escape(identifier)}(?=;)",
            "L" + internal,
            transformed,
        )
        transformed = transformed.replace(
            "net.minecraft." + identifier,
            full_name,
        )
        transformed = transformed.replace(
            "com.mojang." + identifier,
            full_name,
        )

    for identifier, replacement in class_replacements.items():
        transformed = re.sub(rf"\b{re.escape(identifier)}\b", replacement, transformed)
    for identifier in method_ids:
        replacement = mappings["method"].get(identifier)
        if replacement:
            transformed = re.sub(rf"\b{re.escape(identifier)}\b", replacement, transformed)
    for identifier in field_ids:
        replacement = mappings["field"].get(identifier)
        if replacement:
            transformed = re.sub(rf"\b{re.escape(identifier)}\b", replacement, transformed)

    # Add imports in one deterministic block, after the package declaration.
    new_imports = {
        f"import {name};" for name in imports_to_add
    } | static_imports_to_add
    if new_imports:
        lines = transformed.splitlines()
        existing_import_lines = {
            line.strip() for line in lines if IMPORT.match(line)
        }
        new_imports -= existing_import_lines
        if new_imports:
            package_index = next(
                (i for i, line in enumerate(lines) if line.strip().startswith("package ")),
                -1,
            )
            import_indices = [i for i, line in enumerate(lines) if IMPORT.match(line)]
            insert_at = max(import_indices) + 1 if import_indices else package_index + 1
            block = [""] + sorted(new_imports)
            lines[insert_at:insert_at] = block
            transformed = "\n".join(lines) + ("\n" if source.endswith("\n") else "")

    found = Counter(kind for kind, _ in TOKEN.findall(source))
    unresolved = sorted(set(TOKEN.findall(transformed)))
    return transformed, {
        "class_tokens": len(class_ids),
        "method_tokens": len(method_ids),
        "field_tokens": len(field_ids),
        "mapped_class_tokens": sum(x in mappings["class"] for x in class_ids),
        "mapped_method_tokens": sum(x in mappings["method"] for x in method_ids),
        "mapped_field_tokens": sum(x in mappings["field"] for x in field_ids),
        "unresolved_tokens": len(unresolved),
    }


def transform_tree(source_dir: Path, mapping_csv: Path, output_dir: Path):
    mappings = read_mappings(mapping_csv)
    totals = Counter()
    files = sorted(source_dir.rglob("*.java"))
    for source_path in files:
        relative = source_path.relative_to(source_dir)
        target_path = output_dir / relative
        target_path.parent.mkdir(parents=True, exist_ok=True)
        transformed, counts = transform_text(
            source_path.read_text(encoding="utf-8", errors="replace"), mappings
        )
        target_path.write_text(transformed, encoding="utf-8")
        totals.update(counts)

    report_path = output_dir.parent / "REMAP_REPORT.md"
    report = [
        "# Photonics 1.21.11 named-source candidate",
        "",
        "> This output is a mechanically renamed 1.21.11 source baseline. It is not a Minecraft 26.3 port and has not been compiled.",
        "",
        f"- Java files transformed: {len(files)}",
        f"- Unique class identifiers found: {totals['class_tokens']}",
        f"- Unique method identifiers found: {totals['method_tokens']}",
        f"- Unique field identifiers found: {totals['field_tokens']}",
        f"- Class identifier occurrences mapped: {totals['mapped_class_tokens']}",
        f"- Method identifier occurrences mapped: {totals['mapped_method_tokens']}",
        f"- Field identifier occurrences mapped: {totals['mapped_field_tokens']}",
        "",
        "The mapping CSV remains the authoritative provenance for each identifier. Review every changed API and mixin selector before porting it to 26.3.",
        "",
    ]
    report_path.parent.mkdir(parents=True, exist_ok=True)
    report_path.write_text("\n".join(report), encoding="utf-8")
    return report_path, totals


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--source-dir", type=Path, required=True)
    parser.add_argument("--mapping-csv", type=Path, required=True)
    parser.add_argument("--output-dir", type=Path, required=True)
    args = parser.parse_args()
    report, totals = transform_tree(args.source_dir, args.mapping_csv, args.output_dir)
    print(f"Transformed {totals['class_tokens']} class, {totals['method_tokens']} method, and {totals['field_tokens']} field identifiers.")
    print(f"Wrote {report}")


if __name__ == "__main__":
    main()
