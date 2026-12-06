"""Bounded spreadsheet staging and atomic, revision-checked confirmation."""

import csv
import hashlib
import io
import json
import re
import zipfile
from datetime import datetime, timedelta, timezone
from pathlib import PurePosixPath
from xml.etree import ElementTree

from flask import Blueprint, abort, g, request
from sqlalchemy import select

from .auth import protected
from .db import EventSetup, ImportPreview, Ticket, TicketSource, db
from .shared_schema import instant, iso
from .tickets import enabled, organizer_event
from .validation import body

imports = Blueprint("imports", __name__)
MAX_FILE = 5 * 1024 * 1024
MAX_ROWS = 10_000
MAX_EXPANDED = 32 * 1024 * 1024
ALIASES = {
    "holderName": ["name", "full name", "attendee name", "holder name"],
    "holderEmail": ["email", "email address", "attendee email", "holder email"],
    "phone": ["phone", "phone number", "mobile"],
    "ticketType": ["ticket type", "type", "ticket name"],
    "ticketId": ["ticket id", "registration id", "attendee id"],
    "orderId": ["order id", "order number"],
    "status": ["status", "ticket status"],
}


@imports.before_request
def configure_upload():
    if not enabled():
        abort(404)
    # Applies only to this blueprint, leaving unrelated request limits intact.
    request.max_content_length = MAX_FILE + 128 * 1024
    request.max_form_memory_size = 64 * 1024


def canonical(value):
    return re.sub(r"[^a-z0-9]", "", value.lower())


def xml(raw):
    # Spreadsheet XML never needs entities or document type declarations.
    if b"<!DOCTYPE" in raw.upper() or b"<!ENTITY" in raw.upper():
        raise ValueError("Spreadsheet entities are not supported")
    return ElementTree.fromstring(raw)


def xlsx_rows(raw):
    ns = {"s": "http://schemas.openxmlformats.org/spreadsheetml/2006/main"}
    with zipfile.ZipFile(io.BytesIO(raw)) as archive:
        members = archive.infolist()
        if len(members) > 256 or sum(item.file_size for item in members) > MAX_EXPANDED:
            raise ValueError("Expanded spreadsheet is too large")
        if any(item.flag_bits & 1 or "vbaproject" in item.filename.lower() for item in members):
            raise ValueError("Encrypted and macro spreadsheets are not supported")
        if len({item.filename for item in members}) != len(members):
            raise ValueError("Duplicate spreadsheet members")
        strings = []
        if "xl/sharedStrings.xml" in archive.namelist():
            for item in xml(archive.read("xl/sharedStrings.xml")).findall("s:si", ns):
                strings.append("".join(node.text or "" for node in item.findall(".//s:t", ns)))
        workbook = xml(archive.read("xl/workbook.xml"))
        sheets = workbook.findall("s:sheets/s:sheet", ns)
        if len(sheets) != 1:
            raise ValueError("Use a spreadsheet containing exactly one worksheet")
        rid = sheets[0].get("{http://schemas.openxmlformats.org/officeDocument/2006/relationships}id")
        relationships = xml(archive.read("xl/_rels/workbook.xml.rels"))
        relation = next((node for node in relationships if node.get("Id") == rid), None)
        if relation is None or relation.get("TargetMode") == "External":
            raise ValueError("Invalid worksheet reference")
        target = relation.get("Target", "")
        path = PurePosixPath(target.lstrip("/")) if target.startswith("/") else PurePosixPath("xl") / target
        if ".." in path.parts or not str(path).startswith("xl/worksheets/"):
            raise ValueError("Invalid worksheet path")
        root = xml(archive.read(str(path)))
        result = []
        for row in root.findall("s:sheetData/s:row", ns):
            if len(result) > MAX_ROWS:
                raise ValueError("At most 10,000 data rows are allowed")
            values = []
            for cell in row.findall("s:c", ns):
                if cell.find("s:f", ns) is not None:
                    raise ValueError("Replace spreadsheet formulas with literal values")
                reference = cell.get("r", "")
                match = re.fullmatch(r"([A-Z]{1,3})[0-9]+", reference)
                if not match:
                    raise ValueError("Invalid cell reference")
                index = 0
                for char in match[1]:
                    index = index * 26 + ord(char) - 64
                if index > 64:
                    raise ValueError("At most 64 columns are allowed")
                while len(values) < index:
                    values.append("")
                value = cell.findtext("s:v", "", ns)
                if cell.get("t") == "s":
                    value = strings[int(value)]
                elif cell.get("t") == "inlineStr":
                    value = "".join(node.text or "" for node in cell.findall("s:is//s:t", ns))
                values[index - 1] = value
            result.append(values)
        return result


def parse_file(upload):
    raw = upload.stream.read(MAX_FILE + 1)
    if len(raw) > MAX_FILE:
        abort(413, description="Choose a file no larger than 5 MiB")
    try:
        if upload.filename.lower().endswith(".csv"):
            csv.field_size_limit(64 * 1024)
            rows = []
            for row in csv.reader(io.StringIO(raw.decode("utf-8-sig"), newline=""), strict=True):
                rows.append(row)
                if len(rows) > MAX_ROWS + 1:
                    raise ValueError("At most 10,000 data rows are allowed")
        elif upload.filename.lower().endswith(".xlsx"):
            rows = xlsx_rows(raw)
        else:
            raise ValueError("Choose a UTF-8 CSV or XLSX file")
        if not rows or not rows[0] or len(rows[0]) > 64:
            raise ValueError("A header row with at most 64 columns is required")
        headers = [value.strip() for value in rows[0]]
        if len(set(headers)) != len(headers) or any(not value for value in headers):
            raise ValueError("Column headings must be nonempty and unique")
        result = []
        for number, row in enumerate(rows[1:], 2):
            if not any(value.strip() for value in row):
                continue
            if len(row) > len(headers) or any(len(value) > 4096 for value in row):
                raise ValueError(f"Row {number} has too many columns or an oversized cell")
            result.append((number, dict(zip(headers, row + [""] * (len(headers) - len(row))))))
        return headers, result
    except (ValueError, UnicodeError, csv.Error, zipfile.BadZipFile, KeyError, IndexError, ElementTree.ParseError):
        abort(400, description="Could not read file; use a single-sheet CSV/XLSX with literal values and valid headers")


def mapping_for(headers):
    raw = request.form.get("mapping")
    if raw:
        try:
            mapping = json.loads(raw)
        except ValueError:
            abort(400, description="Invalid column mapping")
        if not isinstance(mapping, dict) or set(mapping) - set(ALIASES) or any(v not in headers for v in mapping.values()):
            abort(400, description="Invalid column mapping")
        return mapping
    result = {}
    for field, aliases in ALIASES.items():
        matches = [header for header in headers if canonical(header) in {canonical(field), *(canonical(a) for a in aliases)}]
        if len(matches) == 1:
            result[field] = matches[0]
    return result


def attendee_rows(event_id, rows, mapping):
    staged, issues, seen_ids, seen_emails = [], [], set(), set()
    for number, raw in rows:
        value = {field: raw.get(header, "").strip() for field, header in mapping.items()}
        identifier, address = value.get("ticketId", ""), value.get("holderEmail", "").lower()
        status = value.get("status", "active").lower() or "active"
        error = None
        if len(identifier) > 254 or len(value.get("holderName", "")) > 120 or len(value.get("ticketType", "")) > 120 or len(value.get("phone", "")) > 40 or len(value.get("orderId", "")) > 254:
            error = "A field exceeds its maximum length"
        elif address and (len(address) > 254 or not re.fullmatch(r"[^\s@]+@[^\s@]+\.[^\s@]+", address)):
            error = "Invalid email"
        elif status not in {"active", "confirmed", "paid", "refunded", "cancelled", "canceled", "inactive"}:
            error = "Unrecognized status; choose active, inactive, refunded or cancelled"
        elif not identifier and not address:
            error = "Supply a ticket ID or email"
        key = "id:" + identifier if identifier else "email:" + address
        if key in seen_ids or (not identifier and address in seen_emails):
            error = "Duplicate identity; supply distinct stable ticket IDs"
        seen_ids.add(key)
        if not identifier:
            seen_emails.add(address)
        source = db().scalar(select(TicketSource).where(
            TicketSource.event_id == event_id, TicketSource.provider == "file",
            TicketSource.provider_account == event_id, TicketSource.external_event_id == event_id,
            TicketSource.external_ticket_id == key,
        ))
        target = db().get(Ticket, source.ticket_id) if source else None
        if not identifier and not target and address:
            matches = db().scalars(select(Ticket).where(Ticket.event_id == event_id, Ticket.holder_email == address)).all()
            if len(matches) > 1:
                error = "Email matches multiple tickets; supply a stable ticket ID"
            elif matches:
                target = matches[0]
        if error:
            issues.append({"row": number, "message": error, "blocking": True})
        staged.append(dict(
            row=number, key=key, holderName=value.get("holderName", ""), holderEmail=address or None,
            phone=value.get("phone") or None, ticketType=value.get("ticketType") or "General",
            status="ACTIVE" if status in {"active", "confirmed", "paid"} else "INACTIVE",
            providerStatus=status, orderId=value.get("orderId") or None,
            targetId=target.id if target else None, targetRevision=target.revision if target else None,
        ))
    # Mixing an email fallback with identified tickets for that email is ambiguous.
    counts = {}
    for row in staged:
        if row["holderEmail"]:
            counts[row["holderEmail"]] = counts.get(row["holderEmail"], 0) + 1
    for row in staged:
        if row["key"].startswith("email:") and counts.get(row["holderEmail"], 0) > 1:
            issues.append({"row": row["row"], "message": "Every ticket sharing an email needs a stable ID", "blocking": True})
    return staged, issues


def preview_dto(row):
    return dict(id=row.id, kind=row.kind, revision=row.revision, expiresAt=iso(row.expires_at),
                total=len(row.rows), additions=sum(not r.get("targetId") for r in row.rows),
                updates=sum(bool(r.get("targetId")) for r in row.rows),
                sampleRows=row.rows[:20], issues=row.issues, confirmed=row.result is not None, result=row.result)


@imports.post("/events/<event_id>/imports/<kind>/preview")
@protected
def create_preview(event_id, kind):
    organizer_event(event_id)
    if kind not in {"attendees", "agenda"}:
        abort(404)
    upload = request.files.get("file")
    if upload is None or not upload.filename:
        abort(400, description="Choose a CSV or XLSX file")
    headers, raw = parse_file(upload)
    if kind == "attendees":
        mapping = mapping_for(headers)
        rows, issues = attendee_rows(event_id, raw, mapping)
    else:
        from .setup import agenda_rows

        mapping = {header: header for header in headers}
        rows, issues = agenda_rows(event_id, raw)
    fingerprint = hashlib.sha256(json.dumps([kind, rows], sort_keys=True).encode()).hexdigest()
    preview = ImportPreview(event_id=event_id, actor_user_id=g.user.id, kind=kind, rows=rows,
                            issues=issues, fingerprint=fingerprint,
                            expires_at=datetime.now(timezone.utc) + timedelta(minutes=30))
    db().add(preview)
    db().flush()
    return dict(preview_dto(preview), mapping=mapping, headers=headers), 201


@imports.get("/events/<event_id>/imports/<identifier>")
@protected
def inspect_preview(event_id, identifier):
    organizer_event(event_id)
    row = db().get(ImportPreview, identifier)
    if not row or row.event_id != event_id:
        abort(404)
    return preview_dto(row)


@imports.post("/events/<event_id>/imports/<identifier>/confirm")
@protected
def confirm_preview(event_id, identifier):
    organizer_event(event_id)
    row = db().scalar(select(ImportPreview).where(ImportPreview.id == identifier, ImportPreview.event_id == event_id).with_for_update())
    revision = body(["revision"])["revision"]
    if row is None:
        abort(404)
    if type(revision) is not int or revision != row.revision:
        abort(409, description="Preview revision changed")
    if row.result is not None:
        return row.result
    if instant(row.expires_at) <= datetime.now(timezone.utc):
        abort(410, description="Preview expired; upload again")
    if row.issues:
        abort(409, description="Resolve all blocking rows before confirming")
    if row.kind == "attendees":
        added = updated = 0
        for value in row.rows:
            source = db().scalar(select(TicketSource).where(
                TicketSource.event_id == event_id, TicketSource.provider == "file",
                TicketSource.provider_account == event_id, TicketSource.external_event_id == event_id,
                TicketSource.external_ticket_id == value["key"],
            ))
            target = db().get(Ticket, value["targetId"]) if value["targetId"] else None
            digest = hashlib.sha256(json.dumps({k: v for k, v in value.items() if k not in {"row", "targetId", "targetRevision"}}, sort_keys=True).encode()).hexdigest()
            if source and source.normalized_hash == digest:
                continue
            if source and (not target or source.ticket_id != target.id):
                abort(409, description="Tickets changed since preview; upload again")
            if target and target.revision != value["targetRevision"]:
                abort(409, description="Ticket changed since preview; upload again")
            if not target:
                target = Ticket(event_id=event_id, source="FILE")
                db().add(target)
                db().flush()
                added += 1
            else:
                updated += 1
            from .lifecycle import update_ticket

            update_ticket(target, value)
            if not source:
                source = TicketSource(event_id=event_id, ticket_id=target.id, provider="file", provider_account=event_id,
                                      external_event_id=event_id, external_ticket_id=value["key"])
                db().add(source)
            source.normalized_hash, source.order_id, source.provider_status = digest, value["orderId"], value["providerStatus"]
        result = {"added": added, "updated": updated, "total": len(row.rows)}
    else:
        from .setup import apply_agenda

        result = apply_agenda(event_id, row.rows)
    setup = db().get(EventSetup, event_id)
    if not setup:
        setup = EventSetup(event_id=event_id)
        db().add(setup)
    if row.kind == "attendees":
        setup.attendee_source = "FILE"
    row.result = result
    return result


@imports.get("/events/<event_id>/imports/agenda/template")
@protected
def agenda_template(event_id):
    organizer_event(event_id)
    return "sessionId,title,date,start,end,checkInOpens,checkInCloses,hallId,speakers\n", 200, {
        "Content-Type": "text/csv; charset=utf-8", "Content-Disposition": 'attachment; filename="agenda-template.csv"',
    }
