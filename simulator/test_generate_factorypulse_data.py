import csv
import json
import tempfile
import unittest
from datetime import date
from pathlib import Path

from generate_factorypulse_data import generate


class GeneratorTest(unittest.TestCase):

    def test_shared_fixture_is_reproducible_and_coherent(self):
        with tempfile.TemporaryDirectory() as temp:
            first, second = Path(temp) / "first", Path(temp) / "second"
            options = dict(seed=17, count=24, invalid_every=5, start=date(2027, 1, 15),
                           products=4, components=6, bom_size=3, start_span=4)
            generate(first, **options)
            generate(second, **options)
            for artifact in first.iterdir():
                self.assertEqual(artifact.read_bytes(), (second / artifact.name).read_bytes(), artifact.name)

            orders = json.loads((first / "production-orders.json").read_text())
            bills = [json.loads(line) for line in (first / "bills-of-materials.jsonl").read_text().splitlines()]
            self.assertEqual(24, len(orders))
            self.assertEqual(4, sum(order["units"] == 0 for order in orders))
            self.assertEqual(4, len({order["scheduled_start"] for order in orders}))
            self.assertEqual({"low", "normal", "high"}, {order["urgency"] for order in orders})
            self.assertEqual({bill["productId"] for bill in bills}, {order["product_code"] for order in orders})
            self.assertTrue(all(len({line["componentId"] for line in bill["lines"]}) == 3 for bill in bills))
            with (first / "inventory.csv").open(newline="") as source:
                inventory = {row["component_id"]: row for row in csv.DictReader(source)}
            components = [line["componentId"] for bill in bills for line in bill["lines"]]
            self.assertLess(len(set(components)), len(components))
            self.assertTrue(set(components).issubset(inventory))
            self.assertEqual(1, sum(row["on_hand_quantity"] == "-1" for row in inventory.values()))

    def test_supplier_fixture_preserves_malformed_redelivered_stale_and_conflicting_events(self):
        with tempfile.TemporaryDirectory() as temp:
            output = Path(temp) / "fixture"
            generate(output, 17, 25, 25, date(2027, 1, 15))
            events = [line.split("\t", 1) for line in (output / "supplier-events.tsv").read_text().splitlines()]
            key = "SYN-PUR-17-20"
            payloads = [json.loads(payload) for order, payload in events if order == key]
            self.assertEqual([2, 2, 1, 2], [event["supplier_revision"] for event in payloads])
            self.assertEqual(payloads[0], payloads[1])
            self.assertNotEqual(payloads[0]["expected_delivery_date"], payloads[-1]["expected_delivery_date"])
            self.assertEqual(["SYN-PUR-17-25", "{"], events[-1])


if __name__ == "__main__":
    unittest.main()
