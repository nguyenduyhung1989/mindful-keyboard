// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.search.android

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PlatformImeOptions
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import helium314.keyboard.latin.R
import helium314.keyboard.latin.utils.CloseIcon
import helium314.keyboard.latin.utils.SearchIcon

@Composable
internal fun QuickSearchBottomInputBar(
    queryValue: TextFieldValue,
    onQueryChange: (TextFieldValue) -> Unit,
    palette: QuickSearchPalette,
    focusRequester: FocusRequester,
    focusManager: FocusManager,
    keyboardController: SoftwareKeyboardController?,
    privateImeOptionsMarker: String,
) {
    val textFieldColors = quickSearchBottomBarColors(palette)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.mainBg)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                focusRequester.requestFocus()
                keyboardController?.show()
            }
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        CompositionLocalProvider(
            LocalTextSelectionColors provides textFieldColors.textSelectionColors,
            LocalTextStyle provides LocalTextStyle.current.copy(fontFamily = palette.fontFamily),
        ) {
            QuickSearchBasicField(
                queryValue = queryValue,
                onQueryChange = onQueryChange,
                palette = palette,
                textFieldColors = textFieldColors,
                focusRequester = focusRequester,
                focusManager = focusManager,
                keyboardController = keyboardController,
                privateImeOptionsMarker = privateImeOptionsMarker,
            )
        }
    }
}

@Composable
private fun QuickSearchBasicField(
    queryValue: TextFieldValue,
    onQueryChange: (TextFieldValue) -> Unit,
    palette: QuickSearchPalette,
    textFieldColors: TextFieldColors,
    focusRequester: FocusRequester,
    focusManager: FocusManager,
    keyboardController: SoftwareKeyboardController?,
    privateImeOptionsMarker: String,
) {
    BasicTextField(
        value = queryValue,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .background(palette.searchBg, RoundedCornerShape(22.dp))
            .focusRequester(focusRequester),
        textStyle = TextStyle(
            fontFamily = palette.fontFamily,
            textDirection = TextDirection.Content,
            color = palette.searchText,
            fontSize = 15.sp,
        ),
        onValueChange = onQueryChange,
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Text,
            imeAction = ImeAction.Done,
            platformImeOptions = PlatformImeOptions(privateImeOptionsMarker),
        ),
        keyboardActions = KeyboardActions(onDone = {
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
        }),
        cursorBrush = SolidColor(palette.searchText),
    ) { innerTextField ->
        QuickSearchInputDecoration(
            value = queryValue.text,
            innerTextField = innerTextField,
            colors = textFieldColors,
            fontFamily = palette.fontFamily,
            onTrailingClick = {
                if (queryValue.text.isEmpty()) {
                    focusManager.clearFocus(force = true)
                    keyboardController?.hide()
                } else {
                    onQueryChange(TextFieldValue())
                }
            },
        )
    }
}

@Composable
private fun quickSearchBottomBarColors(palette: QuickSearchPalette): TextFieldColors {
    val placeholder = lerp(palette.searchBg, palette.searchText, 0.5f)
    return TextFieldDefaults.colors().copy(
        unfocusedContainerColor = palette.searchBg,
        focusedContainerColor = palette.searchBg,
        unfocusedTextColor = palette.searchText,
        focusedTextColor = palette.searchText,
        cursorColor = palette.searchText,
        unfocusedLeadingIconColor = palette.searchText,
        focusedLeadingIconColor = palette.searchText,
        unfocusedTrailingIconColor = palette.searchText,
        focusedTrailingIconColor = palette.searchText,
        unfocusedPlaceholderColor = placeholder,
        focusedPlaceholderColor = placeholder,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuickSearchInputDecoration(
    value: String,
    innerTextField: @Composable () -> Unit,
    colors: TextFieldColors,
    fontFamily: FontFamily?,
    onTrailingClick: () -> Unit,
) {
    TextFieldDefaults.DecorationBox(
        value = value,
        colors = colors,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
        visualTransformation = VisualTransformation.None,
        innerTextField = innerTextField,
        placeholder = {
            Text(
                text = stringResource(R.string.quick_search_hint),
                fontFamily = fontFamily,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        leadingIcon = { SearchIcon() },
        trailingIcon = { IconButton(onClick = onTrailingClick) { CloseIcon(android.R.string.cancel) } },
        singleLine = true,
        enabled = true,
        shape = RoundedCornerShape(22.dp),
        interactionSource = remember { MutableInteractionSource() },
    )
}
