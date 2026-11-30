package app.vent

object IosImagePickerBridge {
    var open: (((String?) -> Unit) -> Unit)? = null
}
