// mood_demo.cpp
// Demo END-TO-END: gõ tiếng Việt -> engine bắn callback "tai nghe lén" THẬT (vOnWordCommitted)
// -> MoodBuffer gom câu -> bộ đọc cảm xúc -> cảnh báo nếu tiêu cực.
//
// LƯU Ý: bộ đọc cảm xúc ở đây là PROTOTYPE dùng từ điển (lexicon) — chỉ để chứng minh luồng.
// Sản phẩm thật sẽ thay bằng model on-device (PhoBERT/ONNX). Chỗ thay = hàm analyzeMood().
//
// Build: xem build.sh

#include <cstdio>
#include <string>
#include <vector>
#include <map>
#include "Engine.h"

using namespace std;

// ── Biến cấu hình "vỏ" phải định nghĩa ──
int vLanguage=1, vInputType=0, vFreeMark=0, vCodeTable=0, vSwitchKeyStatus=0;
int vCheckSpelling=1, vUseModernOrthography=1, vQuickTelex=0, vRestoreIfWrongSpelling=1;
int vFixRecommendBrowser=0, vUseMacro=0, vUseMacroInEnglishMode=0, vAutoCapsMacro=0;
int vUseSmartSwitchKey=0, vUpperCaseFirstChar=0, vTempOffSpelling=0, vAllowConsonantZFWJ=0;
int vQuickStartConsonant=0, vQuickEndConsonant=0, vRememberCode=0, vOtherLanguage=1, vTempOffOpenKey=0;

static map<char,Uint16> KEYMAP = {
    {'a',KEY_A},{'b',KEY_B},{'c',KEY_C},{'d',KEY_D},{'e',KEY_E},{'f',KEY_F},{'g',KEY_G},
    {'h',KEY_H},{'i',KEY_I},{'j',KEY_J},{'k',KEY_K},{'l',KEY_L},{'m',KEY_M},{'n',KEY_N},
    {'o',KEY_O},{'p',KEY_P},{'q',KEY_Q},{'r',KEY_R},{'s',KEY_S},{'t',KEY_T},{'u',KEY_U},
    {'v',KEY_V},{'w',KEY_W},{'x',KEY_X},{'y',KEY_Y},{'z',KEY_Z},{' ',KEY_SPACE},
    {'.',KEY_DOT},{',',KEY_COMMA},
};

static string toUtf8(unsigned int cp){
    string s;
    if(cp<0x80) s+=(char)cp;
    else if(cp<0x800){ s+=(char)(0xC0|(cp>>6)); s+=(char)(0x80|(cp&0x3F)); }
    else { s+=(char)(0xE0|(cp>>12)); s+=(char)(0x80|((cp>>6)&0x3F)); s+=(char)(0x80|(cp&0x3F)); }
    return s;
}

// ════════ MoodBuffer: gom các từ engine "nghe" được thành 1 câu ════════
static string g_sentence;
static void onWordCommitted(const wstring& w) {   // <- ĐÂY là callback engine gọi
    string u;
    for (size_t i = 0; i < w.size(); i++) u += toUtf8((unsigned int)w[i]);
    if (!g_sentence.empty()) g_sentence += " ";
    g_sentence += u;
}

// ════════ Bộ đọc cảm xúc (PROTOTYPE lexicon — thay bằng PhoBERT/ONNX sau) ════════
struct Lex { const char* w; int score; const char* cat; };
static Lex LEX[] = {
    // tiêu cực
    {"buồn",-2,"buồn"},{"buồn bã",-2,"buồn"},{"chán",-2,"buồn"},{"chán nản",-2,"buồn"},
    {"chán đời",-3,"buồn"},{"khóc",-2,"buồn"},{"cô đơn",-2,"buồn"},{"tuyệt vọng",-3,"buồn"},
    {"bế tắc",-2,"buồn"},{"nản",-2,"buồn"},{"thất vọng",-2,"buồn"},{"tồi tệ",-2,"buồn"},
    {"tức",-2,"giận"},{"tức giận",-3,"giận"},{"giận",-2,"giận"},{"bực",-2,"giận"},
    {"bực mình",-2,"giận"},{"cáu",-2,"giận"},{"khó chịu",-2,"giận"},{"ghét",-2,"giận"},
    {"mệt",-1,"mệt"},{"mệt mỏi",-2,"mệt"},{"stress",-2,"mệt"},{"áp lực",-2,"mệt"},
    {"căng thẳng",-2,"mệt"},{"kiệt sức",-3,"mệt"},
    {"lo",-1,"lo"},{"lo lắng",-2,"lo"},{"sợ",-1,"lo"},{"sợ hãi",-2,"lo"},
    // tích cực
    {"vui",2,"+"},{"vui vẻ",2,"+"},{"hạnh phúc",3,"+"},{"yêu",2,"+"},{"thích",1,"+"},
    {"tuyệt",2,"+"},{"tuyệt vời",3,"+"},{"ổn",1,"+"},{"khỏe",1,"+"},{"tốt",1,"+"},
    {"cảm ơn",2,"+"},{"biết ơn",2,"+"},{"bình an",2,"+"},{"hài lòng",2,"+"},
    {"thoải mái",2,"+"},{"mừng",2,"+"},
};

struct Mood { int score; string cat; }; // cat = nhóm tiêu cực mạnh nhất
static Mood analyzeMood(const string& sentence) {
    string pad = " " + sentence + " ";
    int total = 0;
    map<string,int> negByCat;
    for (Lex& L : LEX) {
        string needle = string(" ") + L.w + " ";
        if (pad.find(needle) != string::npos) {
            total += L.score;
            if (L.score < 0) negByCat[L.cat] += -L.score;
        }
    }
    string top; int best = 0;
    for (auto& kv : negByCat) if (kv.second > best) { best = kv.second; top = kv.first; }
    return { total, top };
}

static const char* warnFor(const string& cat) {
    if (cat=="giận") return "😤 Câu này nghe đang GIẬN/bực. Khoan gửi đã — lúc nóng giận, tin nhắn dễ làm tổn thương rồi hối hận. Hít thở 10 giây rồi quyết nhé?";
    if (cat=="buồn") return "😔 Nghe bạn đang BUỒN. Có chắc muốn gửi ngay không, hay để lòng dịu lại một chút đã?";
    if (cat=="mệt")  return "😮‍💨 Nghe bạn đang MỆT/căng thẳng. Nghỉ tay vài phút, uống ngụm nước rồi quay lại nhé.";
    if (cat=="lo")   return "🫂 Nghe có vẻ LO LẮNG. Đừng vội — viết ra điều đang lo có khi nhẹ hơn đó.";
    return "Trạng thái đang tiêu cực — cân nhắc trước khi gửi nhé.";
}

// ── lái engine gõ 1 chuỗi Telex ──
static void typeStr(const char* s){
    for (const char* p=s; *p; ++p){
        auto it = KEYMAP.find(*p);
        if (it==KEYMAP.end()) continue;
        vKeyHandleEvent(vKeyEvent::Keyboard, vKeyEventState::KeyDown, it->second, 0, false);
    }
}

static void demo(const char* telex){
    startNewSession();
    g_sentence.clear();          // dọn sạch trước khi gõ câu mới
    typeStr(telex);
    startNewSession();           // flush: bắn nốt từ cuối cùng qua callback

    Mood m = analyzeMood(g_sentence);
    const char* verdict = m.score < 0 ? "TIÊU CỰC ❌" : (m.score > 0 ? "TÍCH CỰC ✅" : "TRUNG TÍNH ➖");
    printf("\n⌨️  gõ Telex : %s\n", telex);
    printf("🎧 nghe được: \"%s\"   (điểm cảm xúc: %+d -> %s)\n", g_sentence.c_str(), m.score, verdict);
    if (m.score < 0)
        printf("⚠️  NHẮC TÂM : %s\n", warnFor(m.cat));
}

int main(){
    vKeyInit();
    vOnWordCommitted = onWordCommitted;   // <- BẬT tai nghe lén (callback thật trong engine)

    printf("════════ DEMO: GÕ TIẾNG VIỆT -> ĐỌC CẢM XÚC -> NHẮC TÂM ════════\n");
    demo("tooi ddang vui ver");          // tôi đang vui vẻ
    demo("camr own banj");               // cảm ơn bạn
    demo("hoom nay meejt quas");         // hôm nay mệt quá
    demo("tooi ddang buoonf");           // tôi đang buồn
    demo("tao ghets cais nayf");         // tao ghét cái này
    printf("\n════════ XONG ════════\n");
    return 0;
}
