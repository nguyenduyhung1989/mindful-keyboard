// mood_journal.cpp
// Demo NỬA THỨ HAI của sản phẩm: hỏi tâm trạng -> LƯU lại -> THỐNG KÊ cả ngày -> ĐƯA giải pháp.
// Phần này sống trong APP CHÍNH (bảng điều khiển ở khay hệ thống), KHÔNG đụng bàn phím/sandbox.
//
// Nó gộp 2 nguồn cảm xúc vào CHUNG một nhật ký:
//   - "hỏi" : chuông tỉnh thức bật lên hỏi "bạn đang thấy thế nào?" (chủ động)
//   - "gõ"  : bàn phím tự bắt cảm xúc lúc gõ (bị động — chính là nửa đã làm ở mood_demo)
//
// Dữ liệu dưới đây là MÔ PHỎNG một ngày để minh hoạ. App thật sẽ ghi nhận theo thời gian thực.

#include <cstdio>
#include <string>
#include <vector>
#include <map>
#include <fstream>

using namespace std;

struct MoodEvent { string time; string emotion; int intensity; string source; };

// phân loại cảm xúc
static string polarity(const string& e){
    if (e=="vui"||e=="ổn"||e=="bình an") return "+";
    if (e=="bình thường")                return "0";
    return "-"; // giận, buồn, mệt, lo
}
static string toCat(const string& e){ // gộp "bực" -> "giận"
    if (e=="bực") return "giận";
    return e;
}
static string partOfDay(const string& hhmm){
    int h = stoi(hhmm.substr(0,2));
    if (h>=5 && h<11)  return "sáng";
    if (h>=11 && h<13) return "trưa";
    if (h>=13 && h<18) return "chiều";
    return "tối";
}

static string barFor(const string& cat){
    if (cat=="giận") return "😤"; if (cat=="buồn") return "😔";
    if (cat=="mệt")  return "😮‍💨"; if (cat=="lo") return "🫂";
    if (cat=="vui")  return "😄"; if (cat=="ổn") return "🙂";
    if (cat=="bình an") return "😌"; return "•";
}

int main(){
    // ── 1. Có nhật ký sẵn chưa? (do chuông/bàn phím ghi ra) ──
    bool hasFile = ifstream("mood_log.csv").good();
    if (!hasFile) {
        // Chưa có -> tự tạo dữ liệu mẫu để chạy độc lập
        vector<MoodEvent> day = {
            {"08:00","bình thường",3,"hỏi"},{"09:30","giận",4,"gõ"},{"10:15","mệt",3,"gõ"},
            {"12:00","mệt",4,"hỏi"},{"14:00","giận",4,"gõ"},{"15:30","bực",5,"gõ"},
            {"16:00","giận",4,"hỏi"},{"18:30","buồn",3,"gõ"},{"21:00","buồn",3,"hỏi"},{"22:30","ổn",3,"gõ"},
        };
        ofstream f("mood_log.csv");
        f << "time,emotion,intensity,source\n";
        for (auto& e : day)
            f << e.time << "," << e.emotion << "," << e.intensity << "," << e.source << "\n";
        printf("💾 (chưa có nhật ký) → tạo dữ liệu mẫu, lưu vào ./mood_log.csv\n");
    } else {
        printf("📖 Đọc nhật ký có sẵn: ./mood_log.csv\n");
    }

    // ── 3. THỐNG KÊ (đọc lại từ file + tổng hợp) ──
    map<string,int> countByCat;       // số lần mỗi cảm xúc
    map<string,int> negByPart;        // số lần tiêu cực theo buổi
    map<string,int> intensityByCat;   // tổng cường độ (để biết cái nào nặng)
    int neg=0, pos=0, neu=0;
    {
        ifstream f("mood_log.csv");
        string line; getline(f,line); // bỏ header
        while (getline(f,line)) {
            if (line.empty()) continue;
            size_t a=line.find(','), b=line.find(',',a+1), c=line.find(',',b+1);
            string t=line.substr(0,a), e=line.substr(a+1,b-a-1);
            int inten=stoi(line.substr(b+1,c-b-1));
            string cat=toCat(e), pol=polarity(e);
            countByCat[cat]++; intensityByCat[cat]+=inten;
            if (pol=="-"){ neg++; negByPart[partOfDay(t)]++; }
            else if (pol=="+") pos++; else neu++;
        }
    }
    int total = neg+pos+neu;

    printf("\n════════ BÁO CÁO CẢM XÚC HÔM NAY ════════\n");
    printf("Tổng %d lần ghi nhận  |  tiêu cực %d  •  tích cực %d  •  trung tính %d\n",
           total, neg, pos, neu);
    printf("Tỉ lệ tiêu cực: %d%%\n\n", total? neg*100/total : 0);

    printf("Phân bố cảm xúc:\n");
    for (auto& kv : countByCat){
        printf("  %-12s ", kv.first.c_str());
        for (int i=0;i<kv.second;i++) printf("%s", barFor(kv.first).c_str());
        printf("  (%d lần)\n", kv.second);
    }

    // cảm xúc tiêu cực nổi trội + buổi cao điểm
    string topNeg; int bestW=0;
    for (auto& kv : countByCat){
        if (polarity(kv.first)=="-" && intensityByCat[kv.first] > bestW){
            bestW = intensityByCat[kv.first]; topNeg = kv.first;
        }
    }
    string peakPart; int bestP=0;
    for (auto& kv : negByPart) if (kv.second>bestP){ bestP=kv.second; peakPart=kv.first; }

    // ── 4. ĐƯA GIẢI PHÁP (tailored theo pattern) ──
    printf("\n💡 NHẬN ĐỊNH & GIẢI PHÁP:\n");
    if (neg==0){
        printf("  Hôm nay bạn khá ổn 🙂 Giữ nhịp này nhé!\n");
    } else {
        printf("  • Hôm nay cảm xúc nổi trội là \"%s\", dồn nhiều vào buổi %s.\n",
               topNeg.c_str(), peakPart.c_str());
        if (topNeg=="giận")
            printf("  • Gợi ý: buổi %s hay căng — trước khi trả lời tin nhắn lúc nóng,\n"
                   "    đặt điện thoại xuống 2 phút. Tối nay đi bộ 10 phút cho hạ nhiệt.\n", peakPart.c_str());
        else if (topNeg=="buồn")
            printf("  • Gợi ý: thử gọi cho một người thân, hoặc viết ra 3 điều biết ơn trước khi ngủ.\n");
        else if (topNeg=="mệt")
            printf("  • Gợi ý: tập thở 4-7-8 (hít 4s - giữ 7s - thở 8s), và ngủ sớm hơn 30 phút tối nay.\n");
        else
            printf("  • Gợi ý: dành 5 phút viết ra điều đang khiến bạn nặng lòng — gọi tên nó ra là nhẹ hơn.\n");
        printf("  • (App thật sẽ vẽ biểu đồ tuần/tháng để thấy xu hướng dài hạn.)\n");
    }
    printf("\n════════ HẾT ════════\n");
    return 0;
}
