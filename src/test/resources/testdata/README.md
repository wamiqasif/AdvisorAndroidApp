# Test data

One JSON file per module, named like the module (e.g. `stock-screener.json`), holding the expected texts and labels captured during the manual pass. Tests read them through `TestDataReader.get("stock-screener", "header.title")` or `getList(...)`, so assertions never hardcode copy. Where the app intentionally differs from the web, note the PRD reference beside the value (for example in a `_prd` entry) so the difference isn't mistaken for a bug. `sample.json` shows the shape.
