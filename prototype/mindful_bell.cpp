// mindful_bell.cpp
// Demo "CHUÔNG TỈNH THỨC": theo lịch (vd mỗi 3 tiếng giờ thức), app rung chuông + hỏi tâm trạng,
// rồi GHI vào nhật ký chung mood_log.csv (nguồn = "hỏi").
//
// Sống trong APP CHÍNH (không đụng bàn phím). Đây là thứ SINH ra các dòng "hỏi" mà mood_journal đọc.
// Bản demo: mô phỏng một ngày, đọc lựa chọn từ bàn phím (stdin). App thật: chạy nền, rung đúng giờ.

#include <cstdio>
#include <string>
#include <vector>
#include <iostream>

using namespace std;

static const char* PROMPTS[] = {
    "Dừng lại 10 giây. Hít một hơi thật sâu... Ngay lúc này, trong lòng bạn là gì?",
    "Tạm rời màn hình một nhịp. Cơ thể bạn đang căng hay đang thả lỏng?",
    "Một khoảnh khắc cho riêng mình. Bạn đang thấy thế nào?",
    "Thở ra chậm. Nếu gọi tên cảm xúc lúc này bằng một từ, đó là từ gì?",
    "Buổi tối rồi. Nhìn lại cả ngày, bạn đang mang tâm trạng nào?",
};

// 1..5 -> cảm xúc
static string emoOf(int c){
    switch(c){
        case 1: return "vui";
        case 2: return "bình thường";
        case 3: return "mệt";
        case 4: return "buồn";
        case 5: return "giận";
        default:return "bình thường";
    }
}

int main(){
    // lịch rung chuông trong ngày (giờ thức), cách ~3 tiếng
    vector<string> schedule = {"08:00","11:00","14:00","17:00","20:00"};

    // ghi nhật ký MỚI cho hôm nay
    FILE* f = fopen("mood_log.csv", "w");
    fprintf(f, "time,emotion,intensity,source\n");

    // (giả lập) vài cảm xúc bàn phím đã âm thầm bắt được trong ngày -> nguồn "gõ"
    // (trong app thật, mood_demo sẽ tự append mấy dòng này khi bạn gõ câu tiêu cực)
    fprintf(f, "09:30,giận,4,gõ\n");
    fprintf(f, "15:30,bực,5,gõ\n");
    fprintf(f, "18:30,buồn,3,gõ\n");

    printf("════════ CHUÔNG TỈNH THỨC (mô phỏng 1 ngày) ════════\n");
    printf("Lịch rung: 08:00 · 11:00 · 14:00 · 17:00 · 20:00\n");

    int n = 0;
    for (size_t i = 0; i < schedule.size(); i++){
        printf("\n\a🔔  [%s]  %s\n", schedule[i].c_str(), PROMPTS[i % 5]);
        printf("     1) 😄 vui   2) 🙂 bình thường   3) 😮‍💨 mệt   4) 😔 buồn   5) 😤 giận\n");
        printf("     → bạn chọn: ");
        fflush(stdout);

        int c;
        if (!(cin >> c)) c = 2;          // hết input -> mặc định "bình thường"
        if (c < 1 || c > 5) c = 2;
        string emo = emoOf(c);

        // cường độ giả lập 3 (app thật cho user kéo thanh 1-5)
        fprintf(f, "%s,%s,3,hỏi\n", schedule[i].c_str(), emo.c_str());
        printf("     ✓ đã ghi: %s\n", emo.c_str());
        n++;
    }
    fclose(f);

    printf("\n💾 Đã ghi %d lần check-in (nguồn \"hỏi\") + cảm xúc bàn phím bắt được (nguồn \"gõ\") vào ./mood_log.csv\n", n);
    printf("👉 Chạy ./mood_journal để xem BÁO CÁO + GIẢI PHÁP cuối ngày.\n");
    return 0;
}
