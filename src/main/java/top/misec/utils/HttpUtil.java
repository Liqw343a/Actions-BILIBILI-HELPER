package top.misec.utils;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.apache.http.Header;
import org.apache.http.HttpEntity;
import org.apache.http.NameValuePair;
import org.apache.http.client.config.RequestConfig;
import org.apache.http.client.methods.CloseableHttpResponse;
import org.apache.http.client.methods.HttpGet;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.entity.StringEntity;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.apache.http.message.BasicNameValuePair;
import org.apache.http.util.EntityUtils;
import top.misec.login.Verify;

import java.io.IOException;
import java.util.Map;
import java.util.Optional;

/**
 * @author Junzhou Liu
 * @create 2020/10/11 4:03
 */

@Slf4j
@Data
public class HttpUtil {
    /**
     * 设置配置请求参数
     * 设置连接主机服务超时时间
     * 设置连接请求超时时间
     * 设置读取数据连接超时时间
     */
    private static final RequestConfig REQUEST_CONFIG = RequestConfig.custom().setConnectTimeout(5000)
            .setConnectionRequestTimeout(5000)
            .setSocketTimeout(10000)
            .build();
    static Verify verify = Verify.getInstance();
    private static String userAgent = "Mozilla/5.0 (Macintosh; Intel Mac OS X 11_2_3) " +
            "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/89.0.4389.90 Safari/537.36 Edg/89.0.774.54";
    private static CloseableHttpClient httpClient = null;
    private static CloseableHttpResponse httpResponse = null;

    public static JsonObject doPost(String url, JsonObject jsonObject) {
        return doPost(url, jsonObject.toString());
    }

    public static JsonObject doPost(String url, String requestBody) {
        return doPost(url, requestBody, null);
    }

    public static JsonObject doPost(String url, String requestBody, Map<String, String> headers) {
        httpClient = HttpClients.createDefault();
        JsonObject resultJson = null;
        // 创建httpPost远程连接实例
        HttpPost httpPost = new HttpPost(url);
        // 设置请求头
        httpPost.setConfig(REQUEST_CONFIG);
        /*
          addHeader：添加一个新的请求头字段。（一个请求头中允许有重名字段。）
          setHeader：设置一个请求头字段，有则覆盖，无则添加。
          有什么好的方式判断key1=value和{"key1":"value"}
         */
        if (requestBody.startsWith("{")) {
            //java的正则表达式咋写......
            httpPost.setHeader("Content-Type", "application/json");
        } else {
            httpPost.setHeader("Content-Type", "application/x-www-form-urlencoded");
        }
        httpPost.setHeader("Connection", "keep-alive");
        httpPost.setHeader("User-Agent", userAgent);
        httpPost.setHeader("Cookie", verify.getVerify());

        if (null != headers && !headers.isEmpty()) {
            for (String key : headers.keySet()) {
                httpPost.setHeader(key, headers.get(key));
            }
        } else {
            httpPost.setHeader("Referer", "https://www.bilibili.com/");
        }
        // 封装post请求参数

        StringEntity stringEntity = new StringEntity(requestBody, "utf-8");

        httpPost.setEntity(stringEntity);

        try {
            // httpClient对象执行post请求,并返回响应参数对象
            httpResponse = httpClient.execute(httpPost);
            resultJson = processResult(httpResponse);
        } catch (Exception e) {
            log.error("", e);
            e.printStackTrace();
        } finally {
            httpResource(httpClient, httpResponse);
        }
        return resultJson;
    }

    /**
     * 访问 B 站首页获取 buvid3 cookie。
     * 缺少 buvid3 时投币、动态等接口容易触发风控（-403 非法访问 / -799 请求过于频繁）。
     */
    public static void initBuvid() {
        try {
            HttpGet httpGet = new HttpGet("https://www.bilibili.com/");
            httpGet.setHeader("User-Agent", userAgent);
            httpGet.setHeader("Connection", "keep-alive");
            httpGet.setConfig(REQUEST_CONFIG);
            CloseableHttpResponse response = null;
            try {
                response = HttpClients.createDefault().execute(httpGet);
                Header[] headers = response.getAllHeaders();
                for (Header header : headers) {
                    if ("Set-Cookie".equalsIgnoreCase(header.getName())) {
                        String value = header.getValue();
                        int idx = value.indexOf("buvid3=");
                        if (idx >= 0) {
                            int end = value.indexOf(';', idx);
                            String buvid = end > idx ? value.substring(idx + 7, end) : value.substring(idx + 7);
                            if (!buvid.isEmpty()) {
                                Verify.getInstance().setBuvid3(buvid);
                                log.info("获取 buvid3 成功");
                                return;
                            }
                        }
                    }
                }
                log.warn("首页响应中未找到 buvid3");
            } finally {
                if (response != null) {
                    response.close();
                }
            }
        } catch (Exception e) {
            log.warn("获取 buvid3 失败: {}", e.getMessage());
        }
    }

    public static JsonObject doGet(String url) {
        return doGet(url, new JsonObject());
    }

    private static NameValuePair getNameValuePair(Map.Entry<String, JsonElement> entry) {
        return new BasicNameValuePair(entry.getKey(), Optional.ofNullable(entry.getValue()).map(Object::toString).orElse(null));
    }

    public static NameValuePair[] getPairList(JsonObject pJson) {
        return pJson.entrySet().parallelStream().map(HttpUtil::getNameValuePair).toArray(NameValuePair[]::new);
    }

    /**
     * GET 请求带风控重试。
     * B 站对同一 IP 的高频请求会返回 HTML 风控页（间歇性出现），
     * 此时退避后重试通常即可拿到正常 JSON。
     */
    public static JsonObject doGet(String url, JsonObject pJson) {
        int maxAttempts = 3;
        JsonObject result = null;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            result = doGetOnce(url, pJson);
            if (result != null && result.has("code")) {
                return result;
            }
            if (attempt < maxAttempts) {
                int wait = attempt * 1500;
                log.warn("接口返回异常（第 {}/{} 次尝试），{} 毫秒后重试: {}", attempt, maxAttempts, wait, url);
                try {
                    Thread.sleep(wait);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return result == null ? new JsonObject() : result;
                }
            }
        }
        log.warn("接口多次重试仍异常，已跳过: {}", url);
        return result == null ? new JsonObject() : result;
    }

    private static JsonObject doGetOnce(String url, JsonObject pJson) {
        // 通过址默认配置创建一个httpClient实例
        httpClient = HttpClients.createDefault();
        JsonObject resultJson = null;
        try {
            // 创建httpGet远程连接实例
            HttpGet httpGet = new HttpGet(url);
            // 设置请求头信息，鉴权
            httpGet.setHeader("Connection", "keep-alive");
            httpGet.setHeader("User-Agent", userAgent);
            httpGet.setHeader("Cookie", verify.getVerify());
            // B 站多数接口校验 Referer，缺失会触发风控（-352/-799）
            httpGet.setHeader("Referer", "https://www.bilibili.com/");
            for (NameValuePair pair : getPairList(pJson)) {
                httpGet.setHeader(pair.getName(), pair.getValue());
            }
            // 为httpGet实例设置配置
            httpGet.setConfig(REQUEST_CONFIG);
            // 执行get请求得到返回对象
            httpResponse = httpClient.execute(httpGet);
            resultJson = processResult(httpResponse);
        } catch (Exception e) {
            e.printStackTrace();
        } finally {
            // 关闭资源
            httpResource(httpClient, httpResponse);
        }
        return resultJson;

    }

    public static JsonObject processResult(CloseableHttpResponse httpResponse) throws IOException {
        JsonObject resultJson = null;
        if (httpResponse != null) {
            int responseStatusCode = httpResponse.getStatusLine().getStatusCode();
            // 从响应对象中获取响应内容
            // 通过返回对象获取返回数据
            HttpEntity entity = httpResponse.getEntity();
            // 通过EntityUtils中的toString方法将结果转换为字符串
            String result = EntityUtils.toString(entity);
            try {
                resultJson = new JsonParser().parse(result).getAsJsonObject();
            } catch (Exception e) {
                // B 站风控会返回 HTML 页面而非 JSON，降级为空对象，避免整个任务链崩溃
                log.warn("接口返回非 JSON 内容（疑似风控拦截），已跳过: {}",
                        result.length() > 200 ? result.substring(0, 200) : result);
                // 降级为结构完整的对象：下游普遍按 code / message / data 取值
                resultJson = new JsonObject();
                resultJson.addProperty("code", -999);
                resultJson.addProperty("message", "接口返回非 JSON 内容（疑似风控拦截）");
                resultJson.add("data", new JsonObject());
            }
            switch (responseStatusCode) {
                case 200:
                    break;
                case 412:
                    log.debug("{}", httpResponse.getStatusLine());
                    break;
                default:
            }
        }
        return resultJson;
    }


    private static void httpResource(CloseableHttpClient httpClient, CloseableHttpResponse response) {
        if (null != response) {
            try {
                response.close();
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
        if (null != httpClient) {
            try {
                httpClient.close();
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
    }

    public static void setUserAgent(String userAgent) {
        HttpUtil.userAgent = userAgent;
    }
}
