package top.misec.login;


/**
 * @author Junzhou Liu
 * @create 2020/10/11 16:49
 */
public class Verify {

    private final static Verify VERIFY = new Verify();
    private static String userId = "";
    private static String sessData = "";
    private static String biliJct = "";
    /** B 站 buvid3，携带后接口风控概率显著降低 */
    private static String buvid3 = "";

    public Verify() {

    }

    /**
     * Cookies信息 从浏览器获取
     *
     * @param userId   uid
     * @param sessData sessData
     * @param biliJct  biliJct or CSRF
     */
    public static void verifyInit(String userId, String sessData, String biliJct) {
        Verify.userId = userId;
        Verify.sessData = sessData;
        Verify.biliJct = biliJct;
    }

    /**
     * 合并cookies
     */
    public static void mergeUserCookies(){

    }

    public static Verify getInstance() {
        return VERIFY;
    }

    public String getUserId() {
        return userId;
    }

    public String getSessData() {
        return sessData;
    }

    public String getBiliJct() {
        return biliJct;
    }

    public void setBuvid3(String buvid) {
        Verify.buvid3 = buvid;
    }

    public String getBuvid3() {
        return buvid3;
    }

    public String getVerify() {
        return "bili_jct=" + getBiliJct() + ";SESSDATA=" + getSessData() + ";DedeUserID=" + getUserId() + ";"
                + (buvid3.isEmpty() ? "" : "buvid3=" + buvid3 + ";");
    }
}
