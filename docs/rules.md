# Rules

Every rule is written in our own words from public standards. The **Verified** column records whether the rule has been checked line by line against the official CBPR+ usage guideline on Swift MyStandards. "Not yet" rules are based on public Swift, PMPG and ISO material and may need adjusting.

Run `project-max rules` to print the list the code actually uses.

## Layers

1. **Parse and type check** (`PARSE-001`, `MSG-001`): the input must be well-formed XML and a pacs.008.001.08 message. DOCTYPE declarations are refused for security.
2. **Schema check** (`SCHEMA-001`): the message is checked against the official ISO 20022 XSD in `src/main/resources/xsd/` (pacs.008.001.08; pacs.002.001.10 is stored for the reject explainer). This catches wrong element names and order, missing mandatory elements, lengths and formats. If the XSD is removed, the check reports `SCHEMA-000` (information only) and the other layers still run. The common schema errors (wrong format, wrong element order, missing element, length, allowed codes, dates and numbers) are rewritten in plain English with a fix; anything else shows the parser's text without namespace noise.
3. **Market and business rules**: the table below.

## Rule list

| Rule | What it checks | Severity | Source | Verified |
| --- | --- | --- | --- | --- |
| GRP-001 | Exactly one transaction per message (NbOfTxs = 1, one CdtTrfTxInf) | Error | CBPR+ pacs.008 usage guideline | Not yet |
| GRP-002 | Settlement method is INDA, INGA or COVE | Error | CBPR+ pacs.008 usage guideline | Not yet |
| TX-001 | UETR is present and is a lowercase UUID version 4 | Error | CBPR+ pacs.008 usage guideline | Not yet |
| TX-002 | Charge bearer is DEBT, CRED or SHAR (SLEV is not allowed) | Error | CBPR+ pacs.008 usage guideline | Not yet |
| DATE-001 | Interbank settlement date is present and valid; warning if before the creation date | Error / Warning | CBPR+ pacs.008 usage guideline | Not yet |
| AGT-002 | Instructing and instructed agents are identified by BIC | Error | CBPR+ pacs.008 usage guideline | Not yet |
| AGT-001 | Every BIC has a valid 8 or 11 character format | Error | ISO 9362 | Yes (format) |
| CCY-001 | Currency codes are valid ISO 4217 codes | Error | ISO 4217 | Yes |
| AMT-001 | Amount decimals do not exceed the currency's minor units (for example JPY has none) | Error | ISO 4217 minor units, CBPR+ | Not yet |
| AMT-002 | Amounts are numbers greater than zero | Error | ISO 20022 amount format | Yes |
| ACC-001 | IBANs have a valid format and pass the mod-97 check digits | Error | ISO 13616 | Yes |
| ADDR-001 | A postal address is not fully unstructured (address lines only) | Error | Swift structured address requirement, PMPG hybrid address guidance | Not yet |
| ADDR-002 | A structured or hybrid address has town name and country | Error | Swift structured address requirement | Not yet |
| ADDR-003 | A hybrid address has at most two address lines | Error | PMPG hybrid address guidance | Not yet |
| CTRY-001 | Country codes are valid ISO 3166 two-letter codes (UK is flagged; use GB) | Error | ISO 3166-1 | Yes |

## Next rules (milestone M2, target 20+)

- Debtor and creditor have a name or an identifier
- Debtor and creditor accounts are identified (IBAN or other account identification)
- Remittance information stays within CBPR+ limits
- Instructed amount and exchange rate are consistent when both are present
- Message identification is unique within a batch of files
- Settlement date is not a weekend for the settlement currency (warning)

## Sample messages

`samples/pacs008/` holds synthetic messages. `expected.csv` lists the rules each one must trigger, and `SampleMessagesTest` checks all of them on every build. To add a case: write the XML, add a line to `expected.csv`.
