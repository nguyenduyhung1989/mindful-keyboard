#ifndef UNICODE
#define UNICODE
#endif
#ifndef _UNICODE
#define _UNICODE
#endif
#include <windows.h>
#include <shlobj.h>
#include <tlhelp32.h>
#include <string>
#include <vector>

#define IDR_MINDFULKEY_EXE      201
#define IDR_EVERYTHING_EXE      202
#define IDR_EVERYTHING_INI      203
#define IDR_EVERYTHING_LICENSE  204

namespace {

std::wstring JoinPath(const std::wstring& a, const std::wstring& b) {
    if (a.empty()) return b;
    if (b.empty()) return a;
    if (a.back() == L'\\' || a.back() == L'/') return a + b;
    return a + L"\\" + b;
}

bool ExtractResourceToFile(HINSTANCE hInst, int resId, const std::wstring& outPath) {
    HRSRC res = FindResourceW(hInst, MAKEINTRESOURCEW(resId), RT_RCDATA);
    if (!res) return false;
    HGLOBAL loaded = LoadResource(hInst, res);
    if (!loaded) return false;
    DWORD size = SizeofResource(hInst, res);
    const void* data = LockResource(loaded);
    if (!data || size == 0) return false;

    HANDLE file = CreateFileW(outPath.c_str(), GENERIC_WRITE, 0, nullptr, CREATE_ALWAYS, FILE_ATTRIBUTE_NORMAL, nullptr);
    if (file == INVALID_HANDLE_VALUE) return false;

    DWORD written = 0;
    BOOL ok = WriteFile(file, data, size, &written, nullptr);
    CloseHandle(file);
    return ok && written == size;
}

void TerminateMatchingProcesses(const std::wstring& prefixOrName, bool matchFullPathPrefix) {
    HANDLE snap = CreateToolhelp32Snapshot(TH32CS_SNAPPROCESS, 0);
    if (snap == INVALID_HANDLE_VALUE) return;

    PROCESSENTRY32W pe = {};
    pe.dwSize = sizeof(pe);
    if (Process32FirstW(snap, &pe)) {
        do {
            bool hit = false;
            if (!matchFullPathPrefix) {
                if (_wcsicmp(pe.szExeFile, prefixOrName.c_str()) == 0) {
                    hit = true;
                }
            } else {
                HANDLE proc = OpenProcess(PROCESS_QUERY_LIMITED_INFORMATION | PROCESS_TERMINATE, FALSE, pe.th32ProcessID);
                if (proc) {
                    wchar_t imgPath[MAX_PATH * 2] = {};
                    DWORD len = static_cast<DWORD>(sizeof(imgPath) / sizeof(imgPath[0]));
                    if (QueryFullProcessImageNameW(proc, 0, imgPath, &len)) {
                        if (_wcsnicmp(imgPath, prefixOrName.c_str(), prefixOrName.size()) == 0) {
                            TerminateProcess(proc, 0);
                            WaitForSingleObject(proc, 3000);
                        }
                    }
                    CloseHandle(proc);
                }
                continue;
            }
            if (hit) {
                HANDLE proc = OpenProcess(PROCESS_TERMINATE | SYNCHRONIZE, FALSE, pe.th32ProcessID);
                if (proc) {
                    TerminateProcess(proc, 0);
                    WaitForSingleObject(proc, 3000);
                    CloseHandle(proc);
                }
            }
        } while (Process32NextW(snap, &pe));
    }
    CloseHandle(snap);
}

bool RunProcessAndWait(const std::wstring& exePath, const std::wstring& args, DWORD timeoutMs) {
    std::wstring cmd = L"\"" + exePath + L"\" " + args;
    std::vector<wchar_t> buf(cmd.begin(), cmd.end());
    buf.push_back(L'\0');

    STARTUPINFOW si = {};
    si.cb = sizeof(si);
    PROCESS_INFORMATION pi = {};
    if (!CreateProcessW(exePath.c_str(), buf.data(), nullptr, nullptr, FALSE,
            CREATE_NO_WINDOW, nullptr, nullptr, &si, &pi)) {
        return false;
    }
    WaitForSingleObject(pi.hProcess, timeoutMs);
    CloseHandle(pi.hThread);
    CloseHandle(pi.hProcess);
    return true;
}

void LaunchDetached(const std::wstring& exePath, const std::wstring& args, const std::wstring& workDir) {
    std::wstring cmd = L"\"" + exePath + L"\"";
    if (!args.empty()) {
        cmd += L" " + args;
    }
    std::vector<wchar_t> buf(cmd.begin(), cmd.end());
    buf.push_back(L'\0');

    STARTUPINFOW si = {};
    si.cb = sizeof(si);
    PROCESS_INFORMATION pi = {};
    if (CreateProcessW(exePath.c_str(), buf.data(), nullptr, nullptr, FALSE,
            args.empty() ? 0 : CREATE_NO_WINDOW, nullptr, workDir.c_str(), &si, &pi)) {
        CloseHandle(pi.hThread);
        CloseHandle(pi.hProcess);
    }
}

void CreateShortcut(const std::wstring& lnkPath, const std::wstring& targetExe, const std::wstring& desc) {
    IShellLinkW* link = nullptr;
    if (SUCCEEDED(CoCreateInstance(CLSID_ShellLink, nullptr, CLSCTX_INPROC_SERVER, IID_PPV_ARGS(&link)))) {
        link->SetPath(targetExe.c_str());
        link->SetDescription(desc.c_str());
        link->SetIconLocation(targetExe.c_str(), 0);
        IPersistFile* pf = nullptr;
        if (SUCCEEDED(link->QueryInterface(IID_PPV_ARGS(&pf)))) {
            pf->Save(lnkPath.c_str(), TRUE);
            pf->Release();
        }
        link->Release();
    }
}

} // namespace

int WINAPI wWinMain(HINSTANCE hInst, HINSTANCE, PWSTR cmdLine, int) {
    bool silent = false;
    if (cmdLine && wcsstr(cmdLine, L"--silent") != nullptr) {
        silent = true;
    }

    if (!silent) {
        int ans = MessageBoxW(
            nullptr,
            L"Cài đặt MindfulKey (Bộ gõ Tiếng Việt Tỉnh thức + Tìm nhanh Everything 1.5).\n\n"
            L"Ứng dụng sẽ được cài vào %LOCALAPPDATA%\\MindfulKey và tự bật Tìm nhanh (Alt + Space) ngay sau khi cài.",
            L"Cài đặt MindfulKey",
            MB_OKCANCEL | MB_ICONINFORMATION);
        if (ans != IDOK) {
            return 0;
        }
    }

    wchar_t localAppData[MAX_PATH] = {};
    if (FAILED(SHGetFolderPathW(nullptr, CSIDL_LOCAL_APPDATA, nullptr, SHGFP_TYPE_CURRENT, localAppData))) {
        if (!silent) {
            MessageBoxW(nullptr, L"Không xác định được thư mục LocalAppData.", L"Lỗi cài đặt MindfulKey", MB_ICONERROR);
        }
        return 1;
    }

    const std::wstring installDir = JoinPath(localAppData, L"MindfulKey");
    const std::wstring evDir = JoinPath(installDir, L"everything");
    SHCreateDirectoryExW(nullptr, evDir.c_str(), nullptr);

    // Đóng bản MindfulKey / OpenKey cũ và riêng tiến trình Everything nằm trong thư mục MindfulKey
    TerminateMatchingProcesses(L"MindfulKey.exe", false);
    TerminateMatchingProcesses(L"OpenKey.exe", false);
    TerminateMatchingProcesses(evDir, true);
    Sleep(300);

    const std::wstring mindfulExe = JoinPath(installDir, L"MindfulKey.exe");
    const std::wstring evExe = JoinPath(evDir, L"Everything.exe");
    const std::wstring evIniTemplate = JoinPath(evDir, L"Everything.ini");
    const std::wstring evLicense = JoinPath(evDir, L"LICENSE.txt");
    const std::wstring evRuntimeIni = JoinPath(evDir, L"Everything-MindfulKey.ini");
    const std::wstring evRuntimeDb = JoinPath(evDir, L"Everything-MindfulKey.db");

    if (!ExtractResourceToFile(hInst, IDR_MINDFULKEY_EXE, mindfulExe) ||
        !ExtractResourceToFile(hInst, IDR_EVERYTHING_EXE, evExe) ||
        !ExtractResourceToFile(hInst, IDR_EVERYTHING_INI, evIniTemplate) ||
        !ExtractResourceToFile(hInst, IDR_EVERYTHING_LICENSE, evLicense)) {
        if (!silent) {
            MessageBoxW(nullptr,
                L"Không thể ghi tệp cài đặt. Vui lòng tắt MindfulKey đang chạy rồi thử lại.",
                L"Lỗi cài đặt MindfulKey",
                MB_ICONERROR);
        }
        return 1;
    }

    if (GetFileAttributesW(evRuntimeIni.c_str()) == INVALID_FILE_ATTRIBUTES) {
        CopyFileW(evIniTemplate.c_str(), evRuntimeIni.c_str(), TRUE);
    }

    if (IsUserAnAdmin()) {
        RunProcessAndWait(evExe, L"-instance MindfulKey -install-service", 10000);
        RunProcessAndWait(evExe, L"-instance MindfulKey -start-service", 10000);
    }

    if (SUCCEEDED(CoInitializeEx(nullptr, COINIT_APARTMENTTHREADED))) {
        wchar_t desktop[MAX_PATH] = {};
        if (SUCCEEDED(SHGetFolderPathW(nullptr, CSIDL_DESKTOPDIRECTORY, nullptr, SHGFP_TYPE_CURRENT, desktop))) {
            CreateShortcut(JoinPath(desktop, L"MindfulKey.lnk"), mindfulExe, L"MindfulKey - Bộ gõ Tỉnh thức & Tìm nhanh");
        }
        wchar_t programs[MAX_PATH] = {};
        if (SUCCEEDED(SHGetFolderPathW(nullptr, CSIDL_PROGRAMS, nullptr, SHGFP_TYPE_CURRENT, programs))) {
            CreateShortcut(JoinPath(programs, L"MindfulKey.lnk"), mindfulExe, L"MindfulKey - Bộ gõ Tỉnh thức & Tìm nhanh");
        }
        CoUninitialize();
    }

    if (!silent) {
        std::wstring evArgs =
            L"-instance MindfulKey -no-app-data -startup -no-tray-icon"
            L" -config \"" + evRuntimeIni + L"\" -db \"" + evRuntimeDb + L"\"";
        LaunchDetached(evExe, evArgs, evDir);
        LaunchDetached(mindfulExe, L"", installDir);

        MessageBoxW(
            nullptr,
            L"Cài đặt MindfulKey hoàn tất!\n\n"
            L"• Nhấn Alt + Space bất kỳ lúc nào để Tìm nhanh tệp & lệnh.\n"
            L"• Chuột phải biểu tượng MindfulKey ở khay hệ thống để chỉnh nhanh.",
            L"Cài đặt MindfulKey",
            MB_OK | MB_ICONINFORMATION);
    }

    return 0;
}
