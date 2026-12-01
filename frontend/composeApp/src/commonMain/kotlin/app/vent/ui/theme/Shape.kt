package app.vent.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

internal val VentShapes =
    Shapes(
        extraSmall = RoundedCornerShape(4.dp),
        small = RoundedCornerShape(8.dp),
        medium = RoundedCornerShape(14.dp), // Button & segment radius: 14dp
        large = RoundedCornerShape(18.dp), // Card radius: 18dp
        extraLarge = RoundedCornerShape(22.dp), // Hero radius: 22dp
    )

internal val VentTagShape = RoundedCornerShape(7.dp)
internal val VentButtonShape = RoundedCornerShape(14.dp)
internal val VentSegContainerShape = RoundedCornerShape(14.dp)
internal val VentSegButtonShape = RoundedCornerShape(11.dp)
internal val VentInputFieldShape = RoundedCornerShape(12.dp)
internal val VentCardShape = RoundedCornerShape(18.dp)
internal val VentPassCardShape = RoundedCornerShape(26.dp)
internal val VentHeroShape = RoundedCornerShape(22.dp)
internal val VentSeatShape = RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp, bottomStart = 5.dp, bottomEnd = 5.dp)
internal val VentHallSeatShape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 4.dp, bottomEnd = 4.dp)
internal val VentBottomSheetShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 0.dp, bottomEnd = 0.dp)
internal val VentDialogDesktopShape = RoundedCornerShape(24.dp)
