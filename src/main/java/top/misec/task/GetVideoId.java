package top.misec.task;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import java.util.Arrays;
import lombok.extern.log4j.Log4j2;
import top.misec.apiquery.ApiList;
import top.misec.login.Verify;
import top.misec.utils.HttpUtil;

import java.util.ArrayList;
import java.util.Random;
import java.util.concurrent.ArrayBlockingQueue;

/**
 * @author @JunzhouLiu
 * @created 2020/11/12 13:17
 */

@Log4j2
@Data
@Slf4j
public class GetVideoId {

    /** 取视频列表全部失败时的兜底 BV 号（B 站经典视频，长期稳定存在） */
    private static final java.util.List<String> FALLBACK_BVIDS = Arrays.asList("BV1xx411c7mD");
    private ArrayList<String> followUpVideoList;
    private ArrayList<String> rankVideoList;
    private ArrayBlockingQueue<String> followUpVideoQueue;

    public GetVideoId() {
        this.followUpVideoList = safeQuery("动态视频列表", this::queryDynamicNew);
        this.rankVideoList = safeQuery("排行榜视频列表", this::regionRanking);
        try {
            videoUpdate("14602398");
        } catch (Exception e) {
            // 该接口对频繁请求会返回 -799，属于锦上添花的功能，失败不影响主流程
            log.warn("获取 UP 主投稿列表失败（接口限流或结构变更），已跳过: {}", e.getMessage());
        }
        if (this.followUpVideoList == null) {
            this.followUpVideoList = new ArrayList<>();
        }
        if (this.rankVideoList == null || this.rankVideoList.isEmpty()) {
            log.warn("排行榜视频列表为空，启用兜底 BV 号");
            this.rankVideoList = new ArrayList<>(FALLBACK_BVIDS);
        }
        if (this.followUpVideoList.size() > 0) {
            this.followUpVideoQueue = new ArrayBlockingQueue<>(followUpVideoList.size());
            this.followUpVideoQueue.addAll(followUpVideoList);
        }
    }

    public void updateAllVideoList() {
        this.followUpVideoList = queryDynamicNew();
        this.rankVideoList = regionRanking();
        if (this.followUpVideoList.size() > 0) {
            this.followUpVideoQueue = new ArrayBlockingQueue<>(followUpVideoList.size());
            this.followUpVideoQueue.addAll(followUpVideoList);
        }
    }

    /**
     * 从动态中获取随机bv号
     */
    public String getFollowUpRandomVideoBvid() {
        if (followUpVideoList.size() == 0) {
            return getRegionRankingVideoBvid();
        }
        Random random = new Random();
        return followUpVideoList.get(random.nextInt(followUpVideoList.size()));
    }

    /**
     * 暂未启用的方法
     *
     * @return 从阻塞队列中获取bv号
     */
    @ExtensionMethod
    public String getFollowUpRecentVideoBvid() {
        return followUpVideoQueue.peek() == null ? getRegionRankingVideoBvid() : followUpVideoQueue.poll();
    }

    /**
     * 排行榜获取随机bv号
     */
    public String getRegionRankingVideoBvid() {
        Random random = new Random();
        return rankVideoList.get(random.nextInt(rankVideoList.size()));
    }

    public ArrayList<String> queryDynamicNew() {
        ArrayList<String> arrayList = new ArrayList<>();
        String urlParameter = "?uid=" + Verify.getInstance().getUserId()
                + "&type_list=8"
                + "&from="
                + "&platform=web";
        JsonObject jsonObject = HttpUtil.doGet(ApiList.queryDynamicNew + urlParameter);
        if (jsonObject == null) {
            return arrayList;
        }
        JsonElement dataElement = jsonObject.get("data");
        if (dataElement == null || !dataElement.isJsonObject()) {
            return arrayList;
        }
        JsonArray jsonArray = dataElement.getAsJsonObject().getAsJsonArray("cards");

        if (jsonArray != null) {
            for (JsonElement videoInfo : jsonArray) {
                JsonObject tempObject = videoInfo.getAsJsonObject().getAsJsonObject("desc");
                if (tempObject == null) {
                    continue;
                }
                JsonElement bvid = tempObject.get("bvid");
                if (bvid != null && !bvid.isJsonNull()) {
                    arrayList.add(bvid.getAsString());
                }
            }
        }
        return arrayList;
    }

    /**
     * 从有限分区中随机返回一个分区rid
     * 后续会更新请求分区
     *
     * @return regionId 分区id
     */
    public int randomRegion() {
        int[] arr = {1, 3, 4, 5, 160, 22, 119};
        return arr[(int) (Math.random() * arr.length)];
    }

    /**
     * 默认请求动画区，3日榜单
     */
    /**
     * 包装取列表类接口，接口异常时降级为空列表而不是让整个任务链崩溃
     */
    private ArrayList<String> safeQuery(String name, java.util.function.Supplier<ArrayList<String>> supplier) {
        try {
            ArrayList<String> list = supplier.get();
            return list == null ? new ArrayList<>() : list;
        } catch (Exception e) {
            log.warn("获取{}失败，已跳过: {}", name, e.getMessage());
            return new ArrayList<>();
        }
    }

    public ArrayList<String> regionRanking() {
        int rid = randomRegion();
        int day = 3;
        return regionRanking(rid, day);
    }

    /**
     * @param rid 分区id 默认为3
     * @param day 日榜，三日榜 周榜 1，3，7
     * @return 随机返回一个aid
     */
    public ArrayList<String> regionRanking(int rid, int day) {

        ArrayList<String> videoList = new ArrayList<>();
        String urlParam = "?rid=" + rid + "&day=" + day;
        JsonObject resultJson = HttpUtil.doGet(ApiList.getRegionRanking + urlParam);
        if (resultJson == null) {
            return videoList;
        }

        JsonElement dataElement = resultJson.get("data");
        JsonArray jsonArray = (dataElement != null && dataElement.isJsonArray()) ? dataElement.getAsJsonArray() : null;

        if (jsonArray != null) {
            for (JsonElement videoInfo : jsonArray) {
                JsonObject tempObject = videoInfo.getAsJsonObject();
                videoList.add(tempObject.get("bvid").getAsString());
            }
        }
        return videoList;
    }
    public void videoUpdate(String mid){
        String urlParam = "?mid=" + mid + "&ps=30&tid=0&pn=1&keyword=&order=pubdate&jsonp=jsonp";
        JsonObject resultJson = HttpUtil.doGet(ApiList.getBvidByCreate + urlParam);
        if (resultJson == null) {
            return;
        }
        JsonElement dataElement = resultJson.get("data");
        if (dataElement == null || !dataElement.isJsonObject()) {
            return;
        }
        JsonElement listElement = dataElement.getAsJsonObject().get("list");
        if (listElement == null || !listElement.isJsonObject()) {
            return;
        }
        JsonArray jsonArray = listElement.getAsJsonObject().getAsJsonArray("vlist");

        if (jsonArray != null) {
            for (JsonElement videoInfo : jsonArray) {
                String bvid=videoInfo.getAsJsonObject().get("bvid").getAsString();
                int play=videoInfo.getAsJsonObject().get("play").getAsInt();
                if(!CoinAdd.isCoin(bvid)&&play>1000){
                    this.rankVideoList.add(bvid);
                    this.followUpVideoList.add(bvid);
                }
            }
        }
    }
}
