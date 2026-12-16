package com.localprojecthub.ai;

import com.localprojecthub.exception.AIException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.concurrent.TimeUnit;

/**
 * 基于 Windows Credential Manager 的 API Key 存储（阶段六任务 4、SRS FR-AI-017）。
 *
 * <p>凭据目标名统一前缀 LocalProjectHub/AI/。通过 PowerShell 内联 C# 调用 Win32 CredMan API
 * （CredWrite/CredRead/CredDelete）读写 generic 凭据；API Key 经环境变量传入脚本，不进入
 * 命令行参数与日志，也不进入数据库、普通配置文件与备份，仅存在于 Windows 凭据保险库。</p>
 *
 * <p>非 Windows 环境或调用失败抛 {@link AIException} 并给出明确提示；此时应用仍可用手动粘贴
 * 模式，基础项目管理功能不受影响（验收 1/2）。</p>
 */
public class WindowsCredentialApiKeyStore implements ApiKeyStore {

    private static final Logger log = LoggerFactory.getLogger(WindowsCredentialApiKeyStore.class);
    private static final String TARGET_PREFIX = "LocalProjectHub/AI/";

    private String target(String providerId) {
        return TARGET_PREFIX + (providerId == null ? "default" : providerId.replaceAll("[^A-Za-z0-9_.-]", "_"));
    }

    private boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase().contains("win");
    }

    /** 自包含 PowerShell 脚本：内联 C# 封装 CredMan API。action=save/load/delete。 */
    private static final String SCRIPT =
        "$ErrorActionPreference='Stop'\n" +
        "$src=@'\n" +
        "using System;\n" +
        "using System.Text;\n" +
        "using System.Runtime.InteropServices;\n" +
        "public static class LphCred {\n" +
        "  [StructLayout(LayoutKind.Sequential, CharSet=CharSet.Unicode)]\n" +
        "  public struct CREDENTIAL {\n" +
        "    public uint Flags; public uint Type; public IntPtr TargetName; public IntPtr Comment;\n" +
        "    public System.Runtime.InteropServices.ComTypes.FILETIME LastWritten;\n" +
        "    public uint CredentialBlobSize; public IntPtr CredentialBlob; public uint Persist;\n" +
        "    public uint AttributeCount; public IntPtr Attributes; public IntPtr TargetAlias; public IntPtr UserName;\n" +
        "  }\n" +
        "  [DllImport(\"advapi32.dll\", CharSet=CharSet.Unicode, SetLastError=true)]\n" +
        "  static extern bool CredWriteW(ref CREDENTIAL c, uint flags);\n" +
        "  [DllImport(\"advapi32.dll\", CharSet=CharSet.Unicode, SetLastError=true)]\n" +
        "  static extern bool CredReadW(string target, uint type, uint flags, out IntPtr cred);\n" +
        "  [DllImport(\"advapi32.dll\")] static extern void CredFree(IntPtr cred);\n" +
        "  [DllImport(\"advapi32.dll\", CharSet=CharSet.Unicode, SetLastError=true)]\n" +
        "  static extern bool CredDeleteW(string target, uint type, uint flags);\n" +
        "  const uint TYPE_GENERIC=1, PERSIST_LOCAL_MACHINE=2;\n" +
        "  public static void Save(string target, string secret){\n" +
        "    var c=new CREDENTIAL(); c.Type=TYPE_GENERIC; c.Persist=PERSIST_LOCAL_MACHINE;\n" +
        "    c.TargetName=Marshal.StringToCoTaskMemUni(target);\n" +
        "    byte[] b=Encoding.UTF8.GetBytes(secret); c.CredentialBlobSize=(uint)b.Length;\n" +
        "    c.CredentialBlob=Marshal.AllocCoTaskMem(b.Length); Marshal.Copy(b,0,c.CredentialBlob,b.Length);\n" +
        "    if(!CredWriteW(ref c,0)) throw new Exception(\"CredWrite 失败: \"+Marshal.GetLastWin32Error());\n" +
        "  }\n" +
        "  public static string Load(string target){\n" +
        "    IntPtr p; if(!CredReadW(target,TYPE_GENERIC,0,out p)) return null;\n" +
        "    try { var c=(CREDENTIAL)Marshal.PtrToStructure(p,typeof(CREDENTIAL));\n" +
        "      byte[] b=new byte[c.CredentialBlobSize]; Marshal.Copy(c.CredentialBlob,b,0,b.Length);\n" +
        "      return Encoding.UTF8.GetString(b); } finally { CredFree(p); }\n" +
        "  }\n" +
        "  public static void Delete(string target){ if(!CredDeleteW(target,TYPE_GENERIC,0)){} }\n" +
        "}\n" +
        "'@\n" +
        "Add-Type -TypeDefinition $src -ReferencedAssemblies System.Runtime.InteropServices\n" +
        "$t=$env:LPH_CRED_TARGET; $a=$env:LPH_CRED_ACTION; $k=$env:LPH_AI_KEY\n" +
        "if($a -eq 'save'){ [LphCred]::Save($t,$k) }\n" +
        "elseif($a -eq 'delete'){ [LphCred]::Delete($t) }\n" +
        "elseif($a -eq 'load'){ $v=[LphCred]::Load($t); if($v){ Write-Output $v } }\n";

    private String runScript(String action, String target, String key) {
        if (!isWindows()) {
            throw new AIException("当前系统不是 Windows，无法使用凭据保险库；请使用手动粘贴模式");
        }
        try {
            // 用 -EncodedCommand 传 Base64(UTF-16LE) 脚本，避免 -Command 方式经 Windows 命令行
            // 解析时剥离内联 C# 中的双引号（如 DllImport("advapi32.dll")），导致 Add-Type 编译失败。
            String encoded = Base64.getEncoder().encodeToString(SCRIPT.getBytes(StandardCharsets.UTF_16LE));
            ProcessBuilder pb = new ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive", "-EncodedCommand", encoded);
            pb.environment().put("LPH_CRED_TARGET", target);
            pb.environment().put("LPH_CRED_ACTION", action);
            pb.environment().put("LPH_AI_KEY", key == null ? "" : key);
            Process p = pb.start();
            StringBuilder out = new StringBuilder();
            StringBuilder err = new StringBuilder();
            try (BufferedReader ro = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8));
                 BufferedReader re = new BufferedReader(new InputStreamReader(p.getErrorStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = ro.readLine()) != null) out.append(line);
                while ((line = re.readLine()) != null) err.append(line);
            }
            boolean done = p.waitFor(15, TimeUnit.SECONDS);
            if (!done) {
                p.destroyForcibly();
                throw new AIException("凭据保险库操作超时");
            }
            if (p.exitValue() != 0) {
                String m = err.toString().trim();
                throw new AIException("凭据保险库操作失败: " + (m.isEmpty() ? "退出码 " + p.exitValue() : m));
            }
            return out.toString().trim();
        } catch (AIException e) {
            throw e;
        } catch (Exception e) {
            throw new AIException("凭据保险库操作异常: " + e.getMessage(), e);
        }
    }

    @Override
    public void save(String providerId, String apiKey) {
        runScript("save", target(providerId), apiKey);
        log.info("API Key 已保存到 Windows 凭据保险库: provider={}", providerId);
    }

    @Override
    public String load(String providerId) {
        String value = runScript("load", target(providerId), null);
        return value == null || value.isEmpty() ? null : value;
    }

    @Override
    public void delete(String providerId) {
        runScript("delete", target(providerId), null);
        log.info("API Key 已从 Windows 凭据保险库删除: provider={}", providerId);
    }

    @Override
    public boolean exists(String providerId) {
        try {
            return load(providerId) != null;
        } catch (AIException e) {
            log.debug("检查 API Key 失败: {}", e.getMessage());
            return false;
        }
    }
}
