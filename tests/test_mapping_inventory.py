import tempfile
import unittest
from pathlib import Path

from tools.mapping_inventory import build_rows


class MappingInventoryTests(unittest.TestCase):
    def test_resolves_class_method_and_field(self):
        with tempfile.TemporaryDirectory() as temporary:
            root = Path(temporary)
            source = root / "src"
            source.mkdir()
            (source / "Example.java").write_text(
                "import net.minecraft.class_1; class Example { class_1 x; "
                "void call(){ method_2(); field_3++; } }",
                encoding="utf-8",
            )
            tiny = root / "1.21.11.tiny"
            tiny.write_text(
                "v1\tofficial\tintermediary\n"
                "CLASS\ta\tnet/minecraft/class_1\n"
                "METHOD\ta\t()V\tx\tmethod_2\n"
                "FIELD\ta\tI\ty\tfield_3\n",
                encoding="utf-8",
            )
            mojang = root / "client.txt"
            mojang.write_text(
                "# mapping metadata comment\n"
                "net.minecraft.Example -> a:\n"
                "    # class metadata comment\n"
                "    1:1:void run() -> x\n"
                "    int count -> y\n",
                encoding="utf-8",
            )

            _files, rows = build_rows(source, tiny, mojang)
            by_id = {row["identifier"]: row for row in rows}
            self.assertEqual(by_id["class_1"]["member_named"], "net.minecraft.Example")
            self.assertEqual(by_id["method_2"]["member_named"], "run")
            self.assertEqual(by_id["field_3"]["member_named"], "count")
            self.assertTrue(all(row["status"] == "mapped" for row in rows))


if __name__ == "__main__":
    unittest.main()
