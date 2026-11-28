// SPDX-License-Identifier: GPL-3.0-only
//
// JNI shell around the OpenKey Vietnamese engine (shared with the Windows build, compiled from
// OpenKey/Sources/OpenKey/engine). This file plays the role of the "shell" that OpenKey expects:
// it defines the global settings the engine declares as extern, feeds it key events and decodes
// the resulting hook state into plain Unicode code points for the Kotlin side.

#include <jni.h>
#include <map>

#include "Engine.h"

// ---- settings the engine expects the shell to define (see Engine.h) ----
int vLanguage = 1;            // 1 = Vietnamese
int vInputType = 0;           // vTelex
int vFreeMark = 0;
int vCodeTable = 0;           // 0 = Unicode
int vSwitchKeyStatus = 0;
int vCheckSpelling = 1;       // always on: auto-restore depends on it
int vUseModernOrthography = 0; // 0 = old style (hoa -> hòa), 1 = new style (hoà)
int vQuickTelex = 0;
int vRestoreIfWrongSpelling = 1;
int vFixRecommendBrowser = 0;
int vUseMacro = 0;
int vUseMacroInEnglishMode = 0;
int vAutoCapsMacro = 0;
int vUseSmartSwitchKey = 0;
int vUpperCaseFirstChar = 0;  // HeliBoard does auto-capitalisation itself
int vTempOffSpelling = 0;
int vAllowConsonantZFWJ = 0;
int vQuickStartConsonant = 0;
int vQuickEndConsonant = 0;
int vRememberCode = 0;
int vOtherLanguage = 1;
int vTempOffOpenKey = 0;

namespace {

vKeyHookState* hookState = nullptr;

struct MappedKey {
    Uint16 keyCode;
    Uint8 caps;
};

// ASCII character (US layout) -> engine key code + shift state. Brackets are intentionally absent:
// in Telex the engine would turn them into ơ / ư, which is not wanted on a phone keyboard.
bool mapChar(jint ch, MappedKey& out) {
    static const std::map<jint, MappedKey> table = {
        {'a', {KEY_A, 0}}, {'b', {KEY_B, 0}}, {'c', {KEY_C, 0}}, {'d', {KEY_D, 0}}, {'e', {KEY_E, 0}},
        {'f', {KEY_F, 0}}, {'g', {KEY_G, 0}}, {'h', {KEY_H, 0}}, {'i', {KEY_I, 0}}, {'j', {KEY_J, 0}},
        {'k', {KEY_K, 0}}, {'l', {KEY_L, 0}}, {'m', {KEY_M, 0}}, {'n', {KEY_N, 0}}, {'o', {KEY_O, 0}},
        {'p', {KEY_P, 0}}, {'q', {KEY_Q, 0}}, {'r', {KEY_R, 0}}, {'s', {KEY_S, 0}}, {'t', {KEY_T, 0}},
        {'u', {KEY_U, 0}}, {'v', {KEY_V, 0}}, {'w', {KEY_W, 0}}, {'x', {KEY_X, 0}}, {'y', {KEY_Y, 0}},
        {'z', {KEY_Z, 0}},
        {'A', {KEY_A, 1}}, {'B', {KEY_B, 1}}, {'C', {KEY_C, 1}}, {'D', {KEY_D, 1}}, {'E', {KEY_E, 1}},
        {'F', {KEY_F, 1}}, {'G', {KEY_G, 1}}, {'H', {KEY_H, 1}}, {'I', {KEY_I, 1}}, {'J', {KEY_J, 1}},
        {'K', {KEY_K, 1}}, {'L', {KEY_L, 1}}, {'M', {KEY_M, 1}}, {'N', {KEY_N, 1}}, {'O', {KEY_O, 1}},
        {'P', {KEY_P, 1}}, {'Q', {KEY_Q, 1}}, {'R', {KEY_R, 1}}, {'S', {KEY_S, 1}}, {'T', {KEY_T, 1}},
        {'U', {KEY_U, 1}}, {'V', {KEY_V, 1}}, {'W', {KEY_W, 1}}, {'X', {KEY_X, 1}}, {'Y', {KEY_Y, 1}},
        {'Z', {KEY_Z, 1}},
        {'1', {KEY_1, 0}}, {'2', {KEY_2, 0}}, {'3', {KEY_3, 0}}, {'4', {KEY_4, 0}}, {'5', {KEY_5, 0}},
        {'6', {KEY_6, 0}}, {'7', {KEY_7, 0}}, {'8', {KEY_8, 0}}, {'9', {KEY_9, 0}}, {'0', {KEY_0, 0}},
        {'!', {KEY_1, 1}}, {'@', {KEY_2, 1}}, {'#', {KEY_3, 1}}, {'$', {KEY_4, 1}}, {'%', {KEY_5, 1}},
        {'^', {KEY_6, 1}}, {'&', {KEY_7, 1}}, {'*', {KEY_8, 1}}, {'(', {KEY_9, 1}}, {')', {KEY_0, 1}},
        {',', {KEY_COMMA, 0}}, {'<', {KEY_COMMA, 1}},
        {'.', {KEY_DOT, 0}}, {'>', {KEY_DOT, 1}},
        {';', {KEY_SEMICOLON, 0}}, {':', {KEY_SEMICOLON, 1}},
        {'\'', {KEY_QUOTE, 0}}, {'"', {KEY_QUOTE, 1}},
        {'/', {KEY_SLASH, 0}}, {'?', {KEY_SLASH, 1}},
        {'\\', {KEY_BACK_SLASH, 0}}, {'|', {KEY_BACK_SLASH, 1}},
        {'-', {KEY_MINUS, 0}}, {'_', {KEY_MINUS, 1}},
        {'=', {KEY_EQUALS, 0}}, {'+', {KEY_EQUALS, 1}},
        {'`', {KEY_BACKQUOTE, 0}}, {'~', {KEY_BACKQUOTE, 1}},
        {' ', {KEY_SPACE, 0}}, {'\n', {KEY_ENTER, 0}}, {'\t', {KEY_TAB, 0}},
    };
    auto it = table.find(ch);
    if (it == table.end()) return false;
    out = it->second;
    return true;
}

// Same decoding as the OpenKey shells (and prototype/test_engine.cpp) for the Unicode code table.
unsigned int decodeChar(Uint32 t) {
    if (t & PURE_CHARACTER_MASK) return t & 0xFFFF;
    if (!(t & CHAR_CODE_MASK)) return keyCodeToCharacter(t);
    return t & 0xFFFF;
}

jintArray makeResult(JNIEnv* env, const jint* values, jsize count) {
    jintArray result = env->NewIntArray(count);
    if (result != nullptr) env->SetIntArrayRegion(result, 0, count, values);
    return result;
}

}  // namespace

extern "C" {

// Sets the user-facing settings and (re)starts the engine. Safe to call repeatedly.
JNIEXPORT void JNICALL
Java_helium314_keyboard_event_VietnameseNativeEngine_nativeConfigure(
        JNIEnv*, jclass, jint inputType, jint modernOrthography, jint quickTelex, jint autoRestore) {
    vInputType = inputType;
    vUseModernOrthography = modernOrthography ? 1 : 0;
    vQuickTelex = quickTelex ? 1 : 0;
    vRestoreIfWrongSpelling = autoRestore ? 1 : 0;
    vCheckSpelling = 1;
    if (hookState == nullptr) hookState = static_cast<vKeyHookState*>(vKeyInit());
    vSetCheckSpelling(); // the engine restores vCheckSpelling from this copy at every word break
    startNewSession();
}

// Ends the current word without producing output (cursor jump, field change, word boundary).
// Uses the same "mouse click" break the desktop shells send, so the engine drops its undo history.
JNIEXPORT void JNICALL
Java_helium314_keyboard_event_VietnameseNativeEngine_nativeBreak(JNIEnv*, jclass) {
    if (hookState == nullptr) return;
    vKeyHandleEvent(vKeyEvent::Mouse, vKeyEventState::MouseDown, 0, 0, false);
    startNewSession();
}

// Feeds one key. ch is the typed ASCII character, or -1 for backspace.
// Returns {code, backspaceCount, newCharCount, codePoint...} (code points in display order),
// or {-1} when the character is not a key the engine knows.
JNIEXPORT jintArray JNICALL
Java_helium314_keyboard_event_VietnameseNativeEngine_nativeKey(JNIEnv* env, jclass, jint ch) {
    const jint none[] = {-1};
    if (hookState == nullptr) return makeResult(env, none, 1);
    Uint16 keyCode;
    Uint8 caps = 0;
    if (ch == -1) {
        keyCode = KEY_DELETE;
    } else {
        MappedKey mapped;
        if (!mapChar(ch, mapped)) return makeResult(env, none, 1);
        keyCode = mapped.keyCode;
        caps = mapped.caps;
    }
    vKeyHandleEvent(vKeyEvent::Keyboard, vKeyEventState::KeyDown, keyCode, caps, false);

    jint values[3 + MAX_BUFF];
    jsize count = 3;
    values[0] = hookState->code;
    values[1] = 0;
    values[2] = 0;
    if (hookState->code == vWillProcess || hookState->code == vRestore ||
        hookState->code == vRestoreAndStartNewSession) {
        values[1] = hookState->backspaceCount;
        // charData is stored in reverse order
        for (int i = hookState->newCharCount - 1; i >= 0 && count < 3 + MAX_BUFF; i--) {
            unsigned int cp = decodeChar(hookState->charData[i]);
            if (cp != 0) values[count++] = static_cast<jint>(cp);
        }
        values[2] = count - 3;
    } else {
        values[0] = vDoNothing; // vBreakWord / vReplaceMaro carry no text for us
    }
    return makeResult(env, values, count);
}

}  // extern "C"
