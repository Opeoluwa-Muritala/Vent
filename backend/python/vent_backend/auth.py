"""Authentication against Ktor's existing users, otp_codes and refresh_tokens."""

import hashlib
import hmac
import secrets
import uuid
from datetime import datetime, timedelta, timezone
from functools import wraps

import jwt
from flask import Blueprint, abort, current_app, g, jsonify, make_response, request
from sqlalchemy import func, select, update
from sqlalchemy import text as sql_text

from .db import AuditLog, Membership, OtpCode, RefreshToken, StaffInvitation, User, db, instant
from .validation import body, email, text

auth = Blueprint("auth", __name__)
REFRESH_COOKIE = "vent_refresh"
REFRESH_COOKIE_PATH = "/api/v1/auth/refresh"
MAX_ACTIVE_SESSIONS = 2


class SessionLimitReached(Exception):
    pass


def digest(value):
    return hmac.new(current_app.config["SECRET_KEY"].encode(), value.encode(), hashlib.sha256).hexdigest()


def token_context(purpose):
    return ("events-pass", "events-staff") if purpose == "pass" else ("vent-api", "vent-clients")


def signed(payload, purpose, lifetime):
    now = datetime.now(timezone.utc)
    issuer, audience = token_context(purpose)
    extras = {"purpose": "admission"} if purpose == "pass" else {}
    return jwt.encode(
        dict(
            payload,
            **extras,
            aud=audience,
            iss=issuer,
            iat=now,
            exp=now + timedelta(seconds=lifetime),
            jti=str(uuid.uuid4()),
        ),
        current_app.config["SECRET_KEY"],
        algorithm="HS256",
    )


def decode(token, purpose):
    issuer, audience = token_context(purpose)
    try:
        claims = jwt.decode(
            token,
            current_app.config["SECRET_KEY"],
            algorithms=["HS256"],
            audience=audience,
            issuer=issuer,
            options={"require": ["exp", "iat", "aud", "iss", "sub", "jti"]},
        )
        if purpose == "pass" and claims.get("purpose") != "admission":
            abort(401)
        return claims
    except jwt.InvalidTokenError:
        abort(401, description="Invalid or expired token")


def protected(function):
    @wraps(function)
    def wrapped(*args, **kwargs):
        token = request.headers.get("Authorization", "")
        if not token.startswith("Bearer "):
            abort(401)
        claims = decode(token[7:], "access")
        try:
            identifier = str(uuid.UUID(claims["sub"]))
            sid = str(uuid.UUID(claims["sid"])) if "sid" in claims else None
        except (ValueError, TypeError, KeyError, AttributeError):
            abort(401)
        g.user = db().get(User, identifier)
        if not g.user:
            abort(401)
        g.refresh_reference = db().get(RefreshToken, sid) if sid else None
        if sid and (
            not g.refresh_reference
            or g.refresh_reference.user_id != identifier
            # Rotation revokes the refresh credential, while the already-issued
            # short-lived access token remains valid. Logout has no replacement
            # and therefore revokes the access token immediately.
            or (g.refresh_reference.revoked_at is not None and g.refresh_reference.replaced_by is None)
            or instant(g.refresh_reference.expires_at) <= datetime.now(timezone.utc)
        ):
            abort(401)
        try:
            for key in ("identifier", "event_id", "session_id", "seat_id"):
                if key in kwargs:
                    kwargs[key] = str(uuid.UUID(kwargs[key]))
        except (ValueError, TypeError, AttributeError):
            abort(400, description="Invalid resource identifier")
        return function(*args, **kwargs)

    return wrapped


def tokens(user, previous=None):
    now = datetime.now(timezone.utc)
    db().scalar(select(User).where(User.id == user.id).with_for_update())
    active_sessions = select(func.count()).select_from(RefreshToken).where(
        RefreshToken.user_id == user.id,
        RefreshToken.revoked_at.is_(None),
        RefreshToken.expires_at > now,
    )
    if previous:
        active_sessions = active_sessions.where(RefreshToken.id != previous.id)
    if db().scalar(active_sessions) >= MAX_ACTIVE_SESSIONS:
        # A new verified login takes precedence. Revoke the oldest active
        # refresh session so the newly verified device can enter immediately.
        # The row lock above serializes concurrent logins for this account.
        oldest_query = select(RefreshToken).where(
            RefreshToken.user_id == user.id,
            RefreshToken.revoked_at.is_(None),
            RefreshToken.expires_at > now,
        )
        if previous:
            oldest_query = oldest_query.where(RefreshToken.id != previous.id)
        oldest = db().scalar(
            oldest_query
            .order_by(RefreshToken.created_at.asc())
            .limit(1)
            .with_for_update()
        )
        if oldest:
            oldest.revoked_at = now
    refresh = secrets.token_urlsafe(48)
    row = RefreshToken(
        user_id=user.id, token_hash=hashlib.sha256(refresh.encode()).hexdigest(), expires_at=now + timedelta(days=30)
    )
    db().add(row)
    db().flush()
    if previous:
        previous.revoked_at, previous.replaced_by = now, row.id
    return dict(
        accessToken=signed({"sub": user.id, "sid": row.id}, "access", 900), refreshToken=refresh, expiresInSeconds=900
    )


def token_response(values):
    origin = request.headers.get("Origin")
    if not origin or origin not in current_app.config["ALLOWED_ORIGINS"]:
        return values
    response = jsonify(dict(values, refreshToken=""))
    response.set_cookie(
        REFRESH_COOKIE,
        values["refreshToken"],
        max_age=30 * 24 * 60 * 60,
        path=REFRESH_COOKIE_PATH,
        secure=True,
        httponly=True,
        samesite="None",
    )
    return response


def can_create_events(user):
    return bool(
        db().scalar(
            select(AuditLog.id)
            .join(OtpCode, AuditLog.resource_id == OtpCode.id)
            .where(
                AuditLog.action == "ORGANIZER_SIGNUP_OTP",
                OtpCode.consumed_at.is_not(None),
                func.lower(OtpCode.email) == func.lower(user.email),
            )
            .limit(1)
        )
    )


def send_code(address, code):
    sender = current_app.config.get("EMAIL_SENDER")
    if sender:
        sender(address, code)
    else:
        from .email_service import deliver

        deliver(address, code)


def auth_lock(address, remote):
    # Across serverless workers, serialize email/IP rate checks in PostgreSQL.
    if db().bind.dialect.name == "postgresql":
        keys = {
            int.from_bytes(hashlib.sha256(value.encode()).digest()[:8], "big", signed=True)
            for value in ("otp:" + address, "remote:" + remote)
        }
        for key in sorted(keys):
            db().execute(sql_text("SELECT pg_advisory_xact_lock(:key)"), {"key": key})


@auth.post("/auth/otp/request")
def request_otp():
    data = body(["email"], ["intent"])
    address = email(data["email"])
    intent = data.get("intent", "ATTENDEE")
    if intent not in {"ATTENDEE", "ORGANIZER"}:
        abort(400, description="Invalid sign-in intent")
    now = datetime.now(timezone.utc)
    remote = request.remote_addr or "unknown"
    auth_lock(address, remote)
    ip_hash = digest("remote:" + remote)
    latest = db().scalar(
        select(OtpCode)
        .where(func.lower(OtpCode.email) == address)
        .order_by(OtpCode.created_at.desc())
        .limit(1)
        .with_for_update()
    )
    if latest and instant(latest.created_at) + timedelta(seconds=30) > now:
        abort(429)
    since = now - timedelta(minutes=1)
    count = db().scalar(
        select(func.count())
        .select_from(OtpCode)
        .where(OtpCode.requested_ip_hash == ip_hash, OtpCode.created_at > since)
    )
    if count >= 20:
        abort(429)
    db().execute(
        update(OtpCode)
        .where(func.lower(OtpCode.email) == address, OtpCode.consumed_at.is_(None))
        .values(consumed_at=now)
    )
    code = f"{secrets.randbelow(1000000):06}"
    otp = OtpCode(
        email=address,
        code_hash=digest("otp:" + address + ":" + code),
        requested_ip_hash=ip_hash,
        expires_at=now + timedelta(minutes=10),
        created_at=now,
    )
    db().add(otp)
    db().flush()
    if intent == "ORGANIZER":
        db().add(AuditLog(action="ORGANIZER_SIGNUP_OTP", resource_type="otp", resource_id=otp.id, payload={}))
    registered = db().scalar(select(User.id).where(func.lower(User.email) == address))
    from .tickets import has_invitation

    if registered or intent == "ORGANIZER" or has_invitation(address):
        send_code(address, code)
    return {"expiresInSeconds": 600, "resendAfterSeconds": 30}, 202


@auth.post("/auth/otp/verify")
def verify_otp():
    data = body(["email", "code"])
    address, code = email(data["email"]), text(data["code"], 6, 6)
    auth_lock(address, request.remote_addr or "unknown")
    otp = db().scalar(
        select(OtpCode)
        .where(func.lower(OtpCode.email) == address, OtpCode.consumed_at.is_(None))
        .order_by(OtpCode.created_at.desc())
        .limit(1)
        .with_for_update()
    )
    now = datetime.now(timezone.utc)
    if not otp or instant(otp.expires_at) <= now:
        abort(401, description="Invalid or expired code")
    if otp.attempts >= 5:
        abort(429)
    otp.attempts += 1
    if not hmac.compare_digest(otp.code_hash, digest("otp:" + address + ":" + code)):
        db().commit()
        abort(401, description="Invalid or expired code")
    otp.consumed_at = now
    user = db().scalar(select(User).where(func.lower(User.email) == address))
    if not user:
        signup = db().scalar(
            select(AuditLog.id).where(AuditLog.action == "ORGANIZER_SIGNUP_OTP", AuditLog.resource_id == otp.id)
        )
        from .tickets import has_invitation

        if not signup and not has_invitation(address):
            abort(403, description="Ask your event organizer to add this email")
        user = User(email=address, name=address.split("@")[0])
        db().add(user)
        db().flush()
    from .tickets import link_verified_holder

    link_verified_holder(user)
    # Staff invitations are bound to the verified email. Completing OTP
    # verification accepts every still-valid invitation for that address;
    # staff never need to copy a token into the client.
    pending_staff = db().scalars(
        select(StaffInvitation)
        .where(
            StaffInvitation.email == address,
            StaffInvitation.accepted_at.is_(None),
            StaffInvitation.revoked_at.is_(None),
            StaffInvitation.expires_at > now,
        )
        .with_for_update()
    ).all()
    for invitation in pending_staff:
        membership = db().get(Membership, (invitation.event_id, user.id))
        if membership is None:
            db().add(Membership(event_id=invitation.event_id, user_id=user.id, role="STAFF"))
        elif membership.role != "STAFF":
            continue
        invitation.accepted_at = now
    try:
        return token_response(tokens(user))
    except SessionLimitReached:
        db().commit()
        return jsonify(code="session_limit_reached", message="This account already has two active sessions. Sign out on another device, then request a new code."), 409


@auth.post("/auth/refresh")
def refresh():
    origin = request.headers.get("Origin")
    raw = request.cookies.get(REFRESH_COOKIE) if origin in current_app.config["ALLOWED_ORIGINS"] else None
    if raw is None:
        raw = body(["refreshToken"])["refreshToken"]
    raw = text(raw, 128, 43)
    row = db().scalar(
        select(RefreshToken)
        .where(RefreshToken.token_hash == hashlib.sha256(raw.encode()).hexdigest(), RefreshToken.revoked_at.is_(None))
        .with_for_update()
    )
    if not row or instant(row.expires_at) <= datetime.now(timezone.utc):
        abort(401)
    user = db().get(User, row.user_id)
    if not user:
        abort(401)
    return token_response(tokens(user, previous=row))


@auth.post("/auth/logout")
@protected
def logout():
    if g.refresh_reference:
        g.refresh_reference.revoked_at = datetime.now(timezone.utc)
    response = make_response("", 204)
    if request.headers.get("Origin") in current_app.config["ALLOWED_ORIGINS"]:
        response.delete_cookie(REFRESH_COOKIE, path=REFRESH_COOKIE_PATH, secure=True, httponly=True, samesite="None")
    return response


@auth.get("/me")
@protected
def me():
    roles = db().scalars(select(Membership).where(Membership.user_id == g.user.id)).all()
    values = {r.role for r in roles}
    role = next(iter(values)) if len(values) == 1 else "MULTIPLE" if values else "UNASSIGNED"
    return {"id": g.user.id, "email": g.user.email, "role": role, "canCreateEvent": can_create_events(g.user)}


@auth.route("/me/preferences", methods=["GET", "PUT"])
@protected
def preferences():
    if request.method == "GET":
        return g.user.preferences
    data = body([], ["bookmarks", "preferences", "reminders", "ratings"])
    result = {}
    for key in ("bookmarks", "preferences", "reminders", "ratings"):
        values = data.get(key, [])
        if key in ("reminders", "ratings"):
            if values == []:
                values = {}
            if not isinstance(values, dict) or len(values) > 200:
                abort(400)
            try:
                result[key] = {text(k, 80): int(v) for k, v in values.items()}
            except (TypeError, ValueError):
                abort(400)
        else:
            if not isinstance(values, list) or len(values) > 200:
                abort(400)
            result[key] = sorted(set(text(v, 200) for v in values))
    g.user.preferences = result
    return "", 204
