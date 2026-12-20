# Project Max

An open-source validator for ISO 20022 payment messages. It checks a cross-border customer credit transfer (**pacs.008.001.08 under CBPR+**) and tells you, for every problem, **where** it is, **why** it fails and **how to fix it**.

```
$ project-max validate samples/pacs008/err-multiple.xml

samples/pacs008/err-multiple.xml (pacs.008.001.08): INVALID - 5 errors, 0 warnings

ERROR   GRP-001    /Document/FIToFICstmrCdtTrf/GrpHdr/NbOfTxs
        Number of transactions is "2"; CBPR+ allows exactly one transaction per pacs.008.
        Fix: Set GrpHdr/NbOfTxs to 1 and send each payment as its own message.

ERROR   GRP-002    /Document/FIToFICstmrCdtTrf/GrpHdr/SttlmInf/SttlmMtd
        Settlement method "CLRG" is not used in CBPR+; CLRG means settlement through a
        clearing system, which does not apply on the Swift network.
        Fix: Use INDA when the receiving (instructed) bank settles by debiting the
        sender's account it holds, INGA when the sending (instructing) bank settles by
        crediting the receiver's account it holds, or COVE when a separate cover payment
        (pacs.009 COV) moves the money.

ERROR   CTRY-001   /Document/FIToFICstmrCdtTrf/CdtTrfTxInf[1]/Dbtr/PstlAdr/Ctry
        "UK" is not a valid ISO country code.
        Fix: Use GB, the ISO code for the United Kingdom. UK is not an ISO 3166 code.
...
```

## Why

Payment messages that fail validation are rejected, delayed or sent to manual repair. Most validators only say "invalid". Payment operations and engineering teams need to know which field is wrong and what to do about it, in plain English. The move to structured postal addresses in CBPR+ makes this more pressing.

## What it checks today

Version 0.1 (in progress) runs three layers:

1. **Parse and type check**: well-formed XML, the right message type, no DOCTYPE (protects against XML entity attacks).
2. **Schema check** against the official ISO 20022 XSD from iso20022.org: element names, order, mandatory fields, lengths and formats.
3. **15 market and business rules**: one transaction per message, settlement method, UETR format, charge bearer, agents, BIC and IBAN checks, currency decimals, structured addresses and country codes.

See [docs/rules.md](docs/rules.md) for every rule and its source.

## Quick start

Needs Java 21 and Maven.

```bash
mvn -B verify                                   # build and run all tests
java -jar target/project-max.jar validate samples/pacs008/valid-basic.xml
java -jar target/project-max.jar validate my-message.xml --json
java -jar target/project-max.jar rules          # list every rule
```

Exit code 0 means every message is valid, 1 means at least one has errors, 2 means a usage or file problem.

## Web demo

```bash
java -jar target/project-max.jar serve          # http://localhost:8080
```

A one-page demo: paste a message or pick a sample and see every finding. The same server offers a JSON API:

| Endpoint | What it does |
| --- | --- |
| `POST /api/validate` | Body: the XML message. Returns the report as JSON. Limit 1 MB. |
| `GET /api/samples` | Lists the sample messages and the rules each one triggers |
| `GET /api/samples/{file}.xml` | Returns one sample message |
| `GET /health` | Returns `ok` |

Messages are validated in memory and never stored or logged.

### Deploy

The repository includes a `Dockerfile` and a Render Blueprint (`render.yaml`). In Render, choose **New > Blueprint** and pick this repository; it deploys the demo as a free web service. Free services sleep after 15 minutes without traffic and take about a minute to wake.

## Design

- **Rules decide, AI explains.** Every finding comes from a deterministic rule with a stable ID. Any future AI layer only explains findings and drafts next steps.
- **No runtime dependencies.** The engine uses only the Java standard library, so it can be embedded in other systems.
- **Synthetic data only.** All sample names, BICs and addresses are invented; the IBANs are published examples.
- **Clean room.** Written from public standards (ISO 20022, ISO 4217, ISO 9362, ISO 13616, ISO 3166, Swift and PMPG public guidance). No vendor code or confidential material.

## Roadmap

| Milestone | What |
| --- | --- |
| M1 | Schema check with the official XSD, error model, command line |
| M2 | 20+ CBPR+ and business rules, 50+ sample messages |
| M3 | REST API (Spring Boot), one-page web screen, Docker, public demo |
| M4 | Reject explainer: why a pacs.002 rejection happened, traced to the field |
| M5 | Address fixer: suggests structured addresses with a confidence score |
| M6 | AI assistant: plain-English answers, personal data masked first |

## Licence

Apache License 2.0.
