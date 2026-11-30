package app.vent.server

import app.vent.api.StoredImageDto
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider
import software.amazon.awssdk.core.sync.RequestBody
import software.amazon.awssdk.regions.Region
import software.amazon.awssdk.services.s3.S3Client
import software.amazon.awssdk.services.s3.S3Configuration
import software.amazon.awssdk.services.s3.model.GetObjectRequest
import software.amazon.awssdk.services.s3.model.PutObjectRequest
import software.amazon.awssdk.services.s3.presigner.S3Presigner
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.URI
import java.time.Duration
import java.util.Base64
import javax.imageio.ImageIO

internal const val MAX_IMAGE_ENCODED = 180_000
private const val MAX_IMAGE_PIXELS = 16_000_000L
private const val IMAGE_SIDE = 1280
private const val URL_SECONDS = 3600L
private const val STORAGE_TIMEOUT_SECONDS = 30L
private const val STORAGE_ATTEMPT_TIMEOUT_SECONDS = 20L

internal fun normalizePhoto(encoded: String): ByteArray =
    try {
        decodePhoto(encoded)
    } catch (error: IOException) {
        throw IllegalArgumentException("invalid_photo", error)
    }

private fun decodePhoto(encoded: String): ByteArray {
    require(encoded.length in 1..MAX_IMAGE_ENCODED) { "invalid_photo_size" }
    val raw = Base64.getDecoder().decode(encoded)
    val input = ImageIO.createImageInputStream(ByteArrayInputStream(raw))
    require(input != null) { "invalid_photo" }
    input.use {
        val readers = ImageIO.getImageReaders(it)
        require(readers.hasNext()) { "invalid_photo" }
        val reader = readers.next()
        try {
            require(reader.formatName.uppercase() in setOf("JPEG", "PNG")) { "invalid_photo_type" }
            reader.input = it
            val width = reader.getWidth(0)
            val height = reader.getHeight(0)
            require(width > 0 && height > 0 && width.toLong() * height <= MAX_IMAGE_PIXELS) { "invalid_photo_dimensions" }
            val source = reader.read(0)
            val ratio = minOf(1.0, IMAGE_SIDE.toDouble() / maxOf(width, height))
            val photo = BufferedImage(maxOf(1, (width * ratio).toInt()), maxOf(1, (height * ratio).toInt()), BufferedImage.TYPE_INT_RGB)
            val graphics = photo.createGraphics()
            try {
                graphics.color = Color.WHITE
                graphics.fillRect(0, 0, photo.width, photo.height)
                graphics.drawImage(source, 0, 0, photo.width, photo.height, null)
            } finally {
                graphics.dispose()
                source.flush()
            }
            return ByteArrayOutputStream().use { output ->
                require(ImageIO.write(photo, "JPEG", output)) { "invalid_photo" }
                photo.flush()
                output.toByteArray()
            }
        } finally {
            reader.dispose()
        }
    }
}

internal class ImageStorage private constructor(
    private val client: S3Client,
    private val signer: S3Presigner,
    private val bucket: String,
) : AutoCloseable {
    fun upload(
        key: String,
        bytes: ByteArray,
    ): StoredImageDto {
        client.putObject(
            PutObjectRequest
                .builder()
                .bucket(bucket)
                .key(key)
                .contentType("image/jpeg")
                .cacheControl("private, max-age=300")
                .build(),
            RequestBody.fromBytes(bytes),
        )
        return describe(key)
    }

    fun describe(key: String): StoredImageDto {
        val request =
            GetObjectRequest
                .builder()
                .bucket(bucket)
                .key(key)
                .build()
        val signed =
            signer.presignGetObject(
                GetObjectPresignRequest
                    .builder()
                    .signatureDuration(Duration.ofSeconds(URL_SECONDS))
                    .getObjectRequest(request)
                    .build(),
            )
        return StoredImageDto(key, signed.url().toExternalForm(), URL_SECONDS)
    }

    override fun close() {
        signer.close()
        client.close()
    }

    companion object {
        fun fromEnvironment(env: Map<String, String> = System.getenv()): ImageStorage? {
            val endpoint = env["AWS_ENDPOINT_URL_S3"]?.takeIf(String::isNotBlank) ?: return null
            val access = env["AWS_ACCESS_KEY_ID"]?.takeIf(String::isNotBlank) ?: return null
            val secret = env["AWS_SECRET_ACCESS_KEY"]?.takeIf(String::isNotBlank) ?: return null
            val uri = URI(endpoint)
            require(uri.scheme == "https" && uri.host != null && uri.userInfo == null && uri.query == null && uri.fragment == null)
            val region = Region.of(env["AWS_REGION"] ?: "us-east-2")
            val credentials = StaticCredentialsProvider.create(AwsBasicCredentials.create(access, secret))
            val configuration = S3Configuration.builder().pathStyleAccessEnabled(true).build()
            val client =
                S3Client
                    .builder()
                    .endpointOverride(uri)
                    .region(region)
                    .credentialsProvider(credentials)
                    .serviceConfiguration(configuration)
                    .overrideConfiguration {
                        it
                            .apiCallTimeout(Duration.ofSeconds(STORAGE_TIMEOUT_SECONDS))
                            .apiCallAttemptTimeout(Duration.ofSeconds(STORAGE_ATTEMPT_TIMEOUT_SECONDS))
                    }.build()
            val signer =
                S3Presigner
                    .builder()
                    .endpointOverride(uri)
                    .region(region)
                    .credentialsProvider(credentials)
                    .serviceConfiguration(configuration)
                    .build()
            return ImageStorage(client, signer, env["S3_BUCKET"] ?: "assets")
        }
    }
}
