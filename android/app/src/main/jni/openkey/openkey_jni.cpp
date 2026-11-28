// SPDX-License-Identifier: GPL-3.0-only
//
// JNI shell around the OpenKey Vietnamese engine (shared with the Windows build, compiled from
// OpenKey/Sources/OpenKey/engine). This file plays the role of the "shell" that OpenKey expects:
// it defines the global settings the engine declares as extern, feeds it key events and decodes
// the resulting hook state into plain Unicode code points for the Kotlin side.

#include <jni.h>
#include <map>
#include <string>
#include <vector>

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
int vAutoCapsMacro = 1;       // "VN" -> "VIET NAM", "Vn" -> "Viet nam" (Laban behaviour)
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

std::string readBytes(JNIEnv* env, jbyteArray array) {
    if (array == nullptr) return std::string();
    jsize length = env->GetArrayLength(array);
    std::string out;
    out.resize(static_cast<size_t>(length));
    if (length > 0) env->GetByteArrayRegion(array, 0, length, reinterpret_cast<jbyte*>(&out[0]));
    return out;
}

// Replaces the engine's macro table with the given UTF-8 shortcut / phrase pairs.
void loadMacros(JNIEnv* env, jobjectArray shortcuts, jobjectArray phrases) {
    initMacroMap(nullptr, 0); // empties the table
    if (shortcuts == nullptr || phrases == nullptr) return;
    jsize count = env->GetArrayLength(shortcuts);
    if (env->GetArrayLength(phrases) < count) count = env->GetArrayLength(phrases);
    for (jsize i = 0; i < count; i++) {
        jbyteArray shortcut = static_cast<jbyteArray>(env->GetObjectArrayElement(shortcuts, i));
        jbyteArray phrase = static_cast<jbyteArray>(env->GetObjectArrayElement(phrases, i));
        std::string shortcutText = readBytes(env, shortcut);
        std::string phraseText = readBytes(env, phrase);
        if (shortcut != nullptr) env->DeleteLocalRef(shortcut);
        if (phrase != nullptr) env->DeleteLocalRef(phrase);
        if (shortcutText.empty()) continue;
        try {
            addMacro(shortcutText, phraseText);
        } catch (...) {
            // text that is not valid UTF-8: skip this entry, keep the rest
        }
    }
}

}  // namespace

extern "C" {

// Sets the user-facing settings and (re)starts the engine. Safe to call repeatedly.
// shortcuts / phrases: parallel arrays of UTF-8 bytes (the text-shortcut table, "Go tat").
JNIEXPORT void JNICALL
Java_helium314_keyboard_event_VietnameseNativeEngine_nativeConfigure(
        JNIEnv* env, jclass, jint inputType, jint modernOrthography, jint quickTelex, jint autoRestore,
        jint useMacro, jint quickStartConsonant, jint quickEndConsonant,
        jobjectArray shortcuts, jobjectArray phrases) {
    vInputType = inputType;
    vUseModernOrthography = modernOrthography ? 1 : 0;
    vQuickTelex = quickTelex ? 1 : 0;
    vRestoreIfWrongSpelling = autoRestore ? 1 : 0;
    vUseMacro = useMacro ? 1 : 0;
    vQuickStartConsonant = quickStartConsonant ? 1 : 0;
    vQuickEndConsonant = quickEndConsonant ? 1 : 0;
    vCheckSpelling = 1;
    loadMacros(env, shortcuts, phrases);
    if (hookState == nullptr) hookState = static_cast<vKeyHookState*>(vKeyInit());
    hookState->macroKey.clear(); // keys of a previous word must not leak into the next shortcut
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

    // A macro phrase can be much longer than a word, so build the result in a vector.
    std::vector<jint> values(3, 0);
    values[0] = hookState->code;
    if (hookState->code == vWillProcess || hookState->code == vRestore ||
        hookState->code == vRestoreAndStartNewSession) {
        values[1] = hookState->backspaceCount;
        // charData is stored in reverse order
        for (int i = hookState->newCharCount - 1; i >= 0; i--) {
            unsigned int cp = decodeChar(hookState->charData[i]);
            if (cp != 0) values.push_back(static_cast<jint>(cp));
        }
    } else if (hookState->code == vReplaceMaro) {
        // backspaceCount is the length of the typed shortcut; macroData holds the phrase in display order
        values[1] = hookState->backspaceCount;
        for (size_t i = 0; i < hookState->macroData.size(); i++) {
            unsigned int cp = decodeChar(hookState->macroData[i]);
            if (cp != 0) values.push_back(static_cast<jint>(cp));
        }
    } else {
        values[0] = vDoNothing; // vBreakWord carries no text for us
    }
    values[2] = static_cast<jint>(values.size()) - 3;
    return makeResult(env, values.data(), static_cast<jsize>(values.size()));
}

}  // extern "C"
