"""Generate deterministic FactoryPulse simulator inputs in a new directory."""
import argparse
import csv
import json
from contextlib import ExitStack
from datetime import date, timedelta
from pathlib import Path
from random import Random
from uuid import NAMESPACE_URL, uuid5


def generate(output: Path, seed: int, count: int, invalid_every: int, start: date) -> None:
    output.mkdir(parents=True, exist_ok=False)
    random = Random(seed)
    revision_time = f"{start - timedelta(days=2)}T10:00:00Z"
    due = (start - timedelta(days=1)).isoformat()

    with ExitStack() as stack:
        def open_file(name):
            return stack.enter_context((output / name).open("w", encoding="utf-8", newline=""))

        def csv_file(name, columns):
            writer = csv.writer(open_file(name), lineterminator="\n")
            writer.writerow(columns.split(","))
            return writer

        orders = open_file("production-orders.json")
        inventory = csv_file("inventory.csv",
                             "component_id,on_hand_quantity,reserved_quantity,rejected_quantity,"
                             "source_version,source_updated_at")
        procurement = csv_file("purchase-orders.csv",
                               "purchase_order_id,supplier_id,component_id,ordered_quantity,received_quantity,"
                               "expected_delivery_date,status,source_version,source_updated_at")
        quality = open_file("quality.sql")
        events = open_file("supplier-events.tsv")
        bills = open_file("bills-of-materials.jsonl")
        orders.write("[\n")
        for index in range(1, count + 1):
            suffix = f"{seed}-{index}"
            order, product, component = (f"SYN-{kind}-{suffix}" for kind in ("PO", "PRODUCT", "PART"))
            purchase = f"SYN-PUR-{suffix}"
            supplier = f"SYN-SUP-{random.randrange(1, 21)}"
            quantity = random.randrange(10, 100)
            invalid = invalid_every > 0 and index % invalid_every == 0

            snapshot = dict(order_number=order, product_code=product, units=0 if invalid else quantity,
                            scheduled_start=start.isoformat(), urgency="normal", state="planned",
                            revision=1, last_modified=revision_time)
            if index > 1:
                orders.write(",\n")
            orders.write(json.dumps(snapshot, separators=(",", ":")))

            inventory.writerow((component, -1 if invalid else quantity - 2, 0, 0, 1, revision_time))
            procurement.writerow((purchase, supplier, component, 2, 0, "bad-date" if invalid else due,
                                  "OPEN", 1, revision_time))

            quality.write("INSERT INTO inspection_results VALUES "
                          f"('SYN-QI-{suffix}', '{component}', 10, {11 if invalid else 0}, "
                          f"'{revision_time}', 1, '{revision_time}');\n")
            bills.write(json.dumps(dict(productId=product,
                                        lines=[dict(componentId=component, quantityPerProduct=1)])) + "\n")

            event = dict(event_id=str(uuid5(NAMESPACE_URL, f"factorypulse:{suffix}:2")),
                         event_type="DELIVERY_DATE_UPDATED", purchase_order_id=purchase,
                         supplier_id=supplier, supplier_revision=2,
                         expected_delivery_date=(start + timedelta(days=index % 2)).isoformat(),
                         occurred_at=revision_time)
            if invalid:
                events.write(purchase + "\t{\n")
                continue
            events.write(purchase + "\t" + json.dumps(event) + "\n")
            if index % 20 == 0:
                events.write(purchase + "\t" + json.dumps(event) + "\n")
                stale = dict(event, event_id=str(uuid5(NAMESPACE_URL, f"factorypulse:{suffix}:1")),
                             supplier_revision=1, expected_delivery_date=due)
                events.write(purchase + "\t" + json.dumps(stale) + "\n")
                conflict = dict(event, event_id=str(uuid5(NAMESPACE_URL, f"factorypulse:{suffix}:conflict")),
                                expected_delivery_date=due)
                events.write(purchase + "\t" + json.dumps(conflict) + "\n")
        orders.write("\n]\n")

    (output / "manifest.json").write_text(json.dumps(dict(seed=seed, count=count, start=start.isoformat(),
                                                         invalid_every=invalid_every), indent=2) + "\n",
                                          encoding="utf-8")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("output", type=Path)
    parser.add_argument("--seed", type=int, default=42)
    parser.add_argument("--count", type=int, default=1000)
    parser.add_argument("--invalid-every", type=int, default=25, help="Use 0 for valid base records only")
    parser.add_argument("--start", type=date.fromisoformat, default=date(2027, 1, 15))
    options = parser.parse_args()
    if options.count < 1 or options.invalid_every < 0:
        parser.error("count must be positive and invalid-every must be nonnegative")
    generate(options.output, options.seed, options.count, options.invalid_every, options.start)


if __name__ == "__main__":
    main()
