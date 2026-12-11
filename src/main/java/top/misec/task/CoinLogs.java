package top.misec.task;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import lombok.extern.log4j.Log4j2;
import top.misec.apiquery.ApiList;
import top.misec.utils.HttpUtil;

/**
 * @author junzhou
 */
@Log4j2
public class CoinLogs implements Task {
    @Override
    public void run() {
        JsonObject jsonObject = HttpUtil.doGet(ApiList.getCionLog);
        if (jsonObject == null || !jsonObject.has("code") || jsonObject.get("code").getAsInt() != 0) {
            log.info("硬币记录查询失败，跳过统计");
            return;
        }
        {
            JsonObject data = jsonObject.getAsJsonObject("data");
            if (data == null) {
                return;
            }
            JsonElement countElement = data.get("count");
            log.info("最近一周共计{}条硬币记录",
                    countElement == null || countElement.isJsonNull() ? 0 : countElement.getAsInt());
            JsonElement listElement = data.get("list");
            JsonArray coinList = (listElement != null && listElement.isJsonArray())
                    ? listElement.getAsJsonArray() : null;
            if (coinList == null) {
                return;
            }

            double income = 0.0;
            double expend = 0.0;
            for (JsonElement jsonElement : coinList) {
                double delta = jsonElement.getAsJsonObject().get("delta").getAsDouble();
                String reason = jsonElement.getAsJsonObject().get("reason").getAsString();
                if (delta > 0) {
                    income += delta;
                }else {
                    expend+=delta;
                }
            }
            log.info("最近一周收入{}个硬币",income);
            log.info("最近一周支出{}个硬币",expend);


        }

    }

    @Override
    public String getName() {
        return "硬币情况统计";
    }
}
