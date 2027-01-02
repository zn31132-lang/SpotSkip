using System;
using System.Diagnostics;
using System.Windows.Forms;
using System.IO;
using System.Text.RegularExpressions;
using System.Threading;
class Restore {
 static string Adb(string command) {
   string sdk=Environment.GetEnvironmentVariable("ANDROID_HOME") ?? Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),@"Android\Sdk");
   string exe=Path.Combine(sdk,@"platform-tools\adb.exe");
   var p=new ProcessStartInfo(exe,"-d "+command);
   p.CreateNoWindow=true;p.UseShellExecute=false;p.RedirectStandardOutput=true;p.RedirectStandardError=true;
   using(var proc=Process.Start(p)){
     var output=proc.StandardOutput.ReadToEndAsync();
     var errors=proc.StandardError.ReadToEndAsync();
     if(!proc.WaitForExit(18000)){proc.Kill();throw new Exception("手机响应超时，请重新连接。");}
     if(proc.ExitCode!=0) throw new Exception("请只连接一台安卓手机，在手机上允许此电脑使用 USB 调试，再双击恢复。");
     return output.Result.Trim();
   }
 }
 static string Shell(string c){return Adb("shell \""+c+"\"");}
 static void Require(bool value,string error){if(!value)throw new Exception(error);}
 static void Run(){
  Require(Adb("get-state")=="device","请连接已授权的安卓手机。");
  Require(Shell("am get-current-user")=="0","请切换到手机主用户。");
  string line=Shell("pm path --user 0 local.spotskip");
  Require(Regex.IsMatch(line,@"^package:/data/app/[A-Za-z0-9./_~=+-]+/base\.apk$"),"请先安装本次构建的轻跳 APK。");
  string apk=line.Substring(8);
  string expected="__BUILD_APK_SHA256__";
  Require(Shell("sha256sum "+apk).StartsWith(expected+" "),"手机上的轻跳安装包与电脑备份不一致，已停止。");
  var m=Regex.Match(Shell("pm list packages --user 0 -U local.spotskip"),@"^package:local\.spotskip uid:(1\d{4})$");
  Require(m.Success,"找不到轻跳的应用编号。");
  string uid=m.Groups[1].Value;
  if(Shell("pidof spotskip_usb || echo none")=="none"){
   Shell("CLASSPATH="+apk+" nohup app_process /system/bin --nice-name=spotskip_usb local.spotskip.Bridge "+uid+" </dev/null >/data/local/tmp/spotskip-local-start.log 2>&1 & sleep 1");
   Thread.Sleep(1700);
  }
  Require(Regex.IsMatch(Shell("pidof spotskip_usb || echo none"),@"^\d+$") && Shell("head -1 /data/local/tmp/spotskip-local-start.log")=="ready","服务未就绪，请打开轻跳查看提示。");
  Shell("am start --user 0 -n local.spotskip/.Home");
 }
 [STAThread] static int Main(string[] args){
  bool silent=args.Length==1 && args[0]=="/test";
  try{Run();if(!silent)MessageBox.Show("跳过服务已启动。请在手机上确认轻跳显示「自动跳过已就绪」，然后即可拔线。","轻跳");return 0;}
  catch(Exception e){if(!silent)MessageBox.Show(e.Message,"轻跳",MessageBoxButtons.OK,MessageBoxIcon.Warning);return 1;}
 }
}
