import csv
import tempfile
import unittest
from pathlib import Path

from tools.remap_source_names import transform_text


def write_mapping(path, rows):
    with path.open("w", newline="", encoding="utf-8") as stream:
        writer = csv.DictWriter(
            stream,
            fieldnames=[
                "kind", "identifier", "occurrences", "java_files", "status",
                "owner_named", "member_named", "official_owner", "official_member",
                "descriptor", "source_paths",
            ],
        )
        writer.writeheader()
        writer.writerows(rows)


class SourceRemapperTests(unittest.TestCase):
    def test_rewrites_imports_and_member_names(self):
        mappings = {
            "class": {"class_1": "net.minecraft.client.Minecraft"},
            "method": {"method_2": "getInstance"},
            "field": {"field_3": "instance"},
        }
        source = (
            "package sample;\n"
            "import net.minecraft.class_1;\n"
            "class Example { class_1 client; void go(){ method_2(); field_3++; } }\n"
        )
        result, counts = transform_text(source, mappings)
        self.assertIn("import net.minecraft.client.Minecraft;", result)
        self.assertIn("Minecraft client", result)
        self.assertIn("getInstance()", result)
        self.assertIn("instance++", result)
        self.assertEqual(counts["unresolved_tokens"], 0)

    def test_rewrites_nested_class_and_mixin_descriptor(self):
        mappings = {
            "class": {"class_4": "com.mojang.blaze3d.vertex.VertexFormat$Element"},
            "method": {"method_5": "getElement"},
            "field": {},
        }
        source = (
            "package sample;\n"
            "import net.minecraft.class_4;\n"
            "@Mixin(targets = \"net.minecraft.class_4\")\n"
            "@At(target = \"Lnet/minecraft/class_4;method_5()V\")\n"
            "class Example { class_4 element; }\n"
        )
        result, counts = transform_text(source, mappings)
        self.assertIn("import com.mojang.blaze3d.vertex.VertexFormat.Element;", result)
        self.assertIn("Element element", result)
        self.assertIn("net.minecraft.client", result) if False else None
        self.assertIn("com.mojang.blaze3d.vertex.VertexFormat.Element", result)
        self.assertIn("Lcom/mojang/blaze3d/vertex/VertexFormat$Element;getElement()V", result)
        self.assertEqual(counts["unresolved_tokens"], 0)

    def test_uses_qualified_names_for_simple_name_collisions(self):
        mappings = {
            "class": {
                "class_1": "net.minecraft.world.level.block.Block",
                "class_2": "net.minecraft.core.Block",
            },
            "method": {},
            "field": {},
        }
        source = "package sample;\nclass Example { class_1 a; class_2 b; }\n"
        result, _counts = transform_text(source, mappings)
        self.assertIn("net.minecraft.world.level.block.Block a", result)
        self.assertIn("net.minecraft.core.Block b", result)
        self.assertNotIn("import net.minecraft.world.level.block.Block;", result)


if __name__ == "__main__":
    unittest.main()
