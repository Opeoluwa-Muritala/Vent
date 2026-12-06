"""Private Neon S3 media, scoped to authenticated event membership."""

import base64
import binascii
import io
import os
import uuid
import warnings
from urllib.parse import urlsplit

import boto3
from botocore.config import Config
from flask import Blueprint, abort, current_app, request
from PIL import Image, ImageOps, UnidentifiedImageError
from sqlalchemy import select

from .auth import protected
from .db import EventImage, Session, db
from .events import access, get
from .validation import body

images = Blueprint("images", __name__)
MAX_SOURCE = 5 * 1024 * 1024
MAX_ENCODED = ((MAX_SOURCE + 2) // 3) * 4
MAX_PIXELS = 16_000_000
URL_LIFETIME = 3600


@images.before_request
def image_upload_limit():
    if request.method == "POST":
        request.max_content_length = MAX_ENCODED + 1024


def normalized_photo(encoded):
    if not isinstance(encoded, str) or not 1 <= len(encoded) <= MAX_ENCODED:
        abort(400, description="Choose a smaller JPEG or PNG photo")
    try:
        raw = base64.b64decode(encoded, validate=True)
        if len(raw) > MAX_SOURCE:
            abort(413, description="Choose a JPEG or PNG no larger than 5 MiB")
        with warnings.catch_warnings():
            warnings.simplefilter("error", Image.DecompressionBombWarning)
            with Image.open(io.BytesIO(raw)) as image:
                if image.format not in {"JPEG", "PNG"} or image.width * image.height > MAX_PIXELS:
                    abort(400, description="Choose a JPEG or PNG photo below 16 megapixels")
                image.load()
                photo = ImageOps.exif_transpose(image).convert("RGB")
                photo.thumbnail((1600, 1600))
                output = io.BytesIO()
                # Re-encode: strip metadata, appended content and active formats.
                photo.save(output, format="JPEG", quality=80)
                return output.getvalue()
    except (
        ValueError,
        binascii.Error,
        OSError,
        UnidentifiedImageError,
        Image.DecompressionBombError,
        Image.DecompressionBombWarning,
    ):
        abort(400, description="Could not read this JPEG or PNG photo")


def storage():
    injected = current_app.config.get("IMAGE_STORAGE")
    if injected is not None:
        return injected, current_app.config.get("S3_BUCKET", "assets")
    cached = current_app.extensions.get("image_storage")
    if cached is not None:
        return cached
    endpoint = os.getenv("AWS_ENDPOINT_URL_S3", "")
    parsed = urlsplit(endpoint)
    access_key, secret_key = os.getenv("AWS_ACCESS_KEY_ID"), os.getenv("AWS_SECRET_ACCESS_KEY")
    if (
        parsed.scheme != "https"
        or not parsed.hostname
        or parsed.username
        or parsed.password
        or parsed.query
        or parsed.fragment
        or not access_key
        or not secret_key
    ):
        abort(503, description="Image storage is not configured")
    client = boto3.client(
        "s3",
        endpoint_url=endpoint,
        region_name=os.getenv("AWS_REGION", "us-east-2"),
        aws_access_key_id=access_key,
        aws_secret_access_key=secret_key,
        config=Config(
            signature_version="s3v4",
            s3={"addressing_style": "path"},
            connect_timeout=5,
            read_timeout=20,
            retries={"max_attempts": 2},
            request_checksum_calculation="when_required",
        ),
    )
    cached = (client, os.getenv("S3_BUCKET", "assets"))
    current_app.extensions["image_storage"] = cached
    return cached


def image_dto(row):
    client, bucket = storage()
    url = client.generate_presigned_url(
        "get_object",
        Params={"Bucket": bucket, "Key": row.object_key},
        ExpiresIn=URL_LIFETIME,
    )
    return {"objectKey": row.object_key, "url": url, "expiresInSeconds": URL_LIFETIME}


@images.get("/events/<event_id>/images")
@protected
def event_images(event_id):
    access(event_id)
    rows = db().scalars(select(EventImage).where(EventImage.event_id == event_id)).all()
    speakers = []
    cover = None
    for row in rows:
        if row.subject == "cover":
            cover = image_dto(row)
        else:
            session = get(Session, row.subject)
            speakers.append({"sessionId": session.id, "title": session.payload["title"], "image": image_dto(row)})
    return {"cover": cover, "speakers": speakers}


def save_image(event_id, subject):
    access(event_id, ["ORGANIZER"])
    if subject != "cover":
        session = get(Session, subject)
        if session.event_id != event_id:
            abort(404)
    photo = normalized_photo(body(["image"])["image"])
    client, bucket = storage()
    key = f"events/{event_id}/{subject}/{uuid.uuid4()}.jpg"
    client.put_object(Bucket=bucket, Key=key, Body=photo, ContentType="image/jpeg", CacheControl="private, max-age=300")
    row = db().get(EventImage, (event_id, subject))
    if row is None:
        row = EventImage(event_id=event_id, subject=subject, object_key=key)
        db().add(row)
    else:
        row.object_key = key
    # Obtain the URL before committing so a signing failure cannot publish a broken reference.
    return image_dto(row), 201


@images.post("/events/<event_id>/images/cover")
@protected
def upload_cover(event_id):
    return save_image(event_id, "cover")


@images.post("/events/<event_id>/images/speakers/<session_id>")
@protected
def upload_speaker(event_id, session_id):
    return save_image(event_id, session_id)
