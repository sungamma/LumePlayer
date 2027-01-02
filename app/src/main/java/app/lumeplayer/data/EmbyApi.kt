package app.lumeplayer.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Emby / Jellyfin API 客户端：登录时用 /System/Info/Public 的
 * ProductName 自动识别服务器类型，差异点集中在此类：
 * - 鉴权头双发：X-Emby-Authorization（Emby）与
 *   Authorization: MediaBrowser ...（Jellyfin 官方方式），值相同，
 *   两边各认一个、互不干扰；token 另走 X-Emby-Token 头。
 * - 直连地址：api_key 两边都认，Jellyfin 再加 ApiKey 参数保险。
 * - 其余已用接口（Views/Resume/NextUp/Latest/Items 查询与分页筛选/
 *   Seasons/Episodes/Similar/收藏/已看/Persons/Search Hints/
 *   PlaybackInfo/Sessions Playing 进度上报/图片）两边同路径同参数，
 *   按 Jellyfin 官方 API 文档逐项核对一致。
 * 保留服务器反向代理路径前缀；token 只走请求头/直连参数，不打日志。
 */
class EmbyApi(private val session: ServerSession?) {
    /** 页面缓存范围键（服务器+用户，不含 token）：防跨服串缓存。 */
    val cacheScope: String =
        session?.let { it.serverUrl + "|" + it.userId } ?: "none"

    companion object {
        const val CLIENT_NAME = "LumePlayer"
        private const val POOL_LIMIT = 3000
        private const val PEOPLE_POOL_LIMIT = 2000
        private const val POOL_TTL_MS = 5 * 60 * 1000L
        private const val NEGOTIATION_TTL_MS = 60 * 1000L
        const val VERSION = "0.1.0"
        /** 自定义 UA/设备名（设置→网络与代理，空=默认；启动与改设置时注入）。 */
        @Volatile var customUserAgent: String = ""
        @Volatile var customDeviceName: String = ""
        val userAgent: String
            get() = customUserAgent.ifBlank { "$CLIENT_NAME/$VERSION" }
        val deviceName: String
            get() = customDeviceName.ifBlank { "Android" }
        private val JSON = "application/json; charset=utf-8".toMediaType()
        val deviceId: String = UUID.randomUUID().toString().replace("-", "").take(16)

        /** MediaBrowser 鉴权头值（纯函数，可单测）；无 token 时不带 Token 段。 */
        fun authHeaderValue(client: String, device: String, deviceId: String,
                            version: String, token: String?): String {
            val base = "MediaBrowser Client=\"$client\", Device=\"$device\", " +
                "DeviceId=\"$deviceId\", Version=\"$version\""
            return if (token.isNullOrBlank()) base else "$base, Token=\"$token\""
        }

        fun normalizeServerUrl(raw: String): String =
            ServerAddressLogic.candidates(raw).firstOrNull()
                ?: raw.trim().replace('：', ':').trimEnd('/')
    }

    // 与 DV 内核共用连接池（SharedHttp），起播复用已建连接
    // 服务器线路（走服务器代理，与更新代理分开）
    private val http get() = SharedHttp.serverClient

    // 搜索本地候选池缓存（包含/模糊/拼音匹配兜底用，5 分钟内复用，
    // 避免每次防抖搜索都全库拉一遍）；拉取失败时为空，只用服务器结果
    @Volatile private var itemPool: List<MediaItem> = emptyList()
    @Volatile private var itemPoolAt: Long = 0
    @Volatile private var peoplePool: List<Person> = emptyList()
    @Volatile private var peoplePoolAt: Long = 0

    private fun authHeader(token: String?): String =
        authHeaderValue(CLIENT_NAME, deviceName, deviceId, VERSION, token)

    private suspend fun request(
        method: String, path: String, body: JSONObject? = null,
        baseUrl: String = session?.serverUrl ?: "", token: String? = session?.accessToken,
    ): JSONObject {
        val value = requestRaw(method, path, body, baseUrl, token)
        return value as? JSONObject ?: JSONObject()
    }

    /** 原始请求：响应可能是对象，也可能是顶层数组（如 Items/Latest）。 */
    private suspend fun requestRaw(
        method: String, path: String, body: JSONObject? = null,
        baseUrl: String = session?.serverUrl ?: "", token: String? = session?.accessToken,
    ): Any? = withContext(Dispatchers.IO) {
        val builder = Request.Builder()
            .url(baseUrl.trimEnd('/') + path)
            .header("X-Emby-Authorization", authHeader(token))
            // Jellyfin 官方鉴权头（值与上面相同）；Emby 忽略多余的头
            .header("Authorization", authHeader(token))
            .header("Accept", "application/json")
            .header("User-Agent", userAgent)
        if (!token.isNullOrBlank()) builder.header("X-Emby-Token", token)
        when (method) {
            "POST" -> builder.post((body?.toString() ?: "{}").toRequestBody(JSON))
            "DELETE" -> builder.delete()
            else -> builder.get()
        }
        http.newCall(builder.build()).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw ApiException(resp.code, "服务器返回 ${resp.code}")
            if (text.isBlank()) JSONObject() else org.json.JSONTokener(text).nextValue()
        }
    }

    /**
     * 登录：先取 /System/Info/Public 识别 Emby/Jellyfin（失败不阻断，
     * 按 Emby 兼容处理），再 AuthenticateByName（两边同接口同响应）。
     */
    suspend fun login(serverUrlRaw: String, userName: String,
                      password: String): ServerSession =
        login(serverUrlRaw, ServerAddressLogic.CHOICE_AUTO, "",
            userName, password)

    /**
     * 按候选地址依次登录：先探 /System/Info/Public，连通才发
     * 账号密码（避免错协议上反复试密码）；探活不通自动试下一个
     * 协议；全部探活失败时在首选地址直试一次登录。成功后实际
     * 连通的完整地址写入 session 落盘保存。
     */
    suspend fun login(serverRaw: String, protocolChoice: String,
                      portText: String, userName: String,
                      password: String): ServerSession {
        val candidates = ServerAddressLogic.candidates(
            serverRaw, protocolChoice, portText)
        require(candidates.isNotEmpty()) { "请填写服务器地址" }
        var lastError: Throwable? = null
        for (base in candidates) {
            val publicInfo = runCatching {
                Parser.parsePublicInfo(requestRaw(
                    "GET", "/System/Info/Public", null, base, null))
            }.onFailure { lastError = it }.getOrNull()
                ?: continue
            return authenticate(base, publicInfo, userName, password)
        }
        // 探活全失败（个别服务器关了公开信息）：首选地址直试登录
        return runCatching {
            authenticate(candidates.first(), null, userName, password)
        }.getOrElse { throw lastError ?: it }
    }

    private suspend fun authenticate(
        base: String, publicInfo: PublicServerInfo?,
        userName: String, password: String): ServerSession {
        val body = JSONObject().put("Username", userName).put("Pw", password)
        val json = request("POST", "/Users/AuthenticateByName", body, base, null)
        val user = json.optJSONObject("User")
            ?: throw ApiException(0, "登录响应缺少用户信息")
        return ServerSession(
            serverUrl = base,
            userId = user.optString("Id"),
            userName = user.optString("Name", userName),
            accessToken = json.optString("AccessToken"),
            serverName = publicInfo?.serverName
                ?: json.optString("ServerId").ifBlank { null },
            kind = publicInfo?.kind ?: ServerKind.EMBY,
        )
    }

    /**
     * 条目祖先链（媒体库→剧→季等文件夹层级，下载保持 Emby
     * 组织结构用）：Emby 走 /Users/{id}/Items/{item}/Ancestors，
     * Jellyfin 走 /Items/{item}/Ancestors，依次尝试，失败返回空
     * （调用方按类型拼兜底结构，不阻断下载）。
     */
    suspend fun ancestors(itemId: String): List<MediaItem> {
        val s = session ?: return emptyList()
        for (path in listOf(
            "/Users/${s.userId}/Items/$itemId/Ancestors",
            "/Items/$itemId/Ancestors?UserId=${s.userId}",
        )) {
            val result = runCatching {
                val raw = requestRaw("GET", path)
                when (raw) {
                    is JSONArray -> (0 until raw.length()).mapNotNull {
                        raw.optJSONObject(it)?.let(::parseItem) }
                    else -> Parser.parseItems(raw)
                }
            }.getOrNull()
            if (!result.isNullOrEmpty()) return result
        }
        return emptyList()
    }

    suspend fun libraries(): List<LibraryView> {
        val s = requireSession()
        val raw = requestRaw("GET", "/Users/${s.userId}/Views?IncludeHidden=false")
        return Parser.parseLibraries(raw).map {
            it.copy(serverKey = accountKey) }
    }

    /**
     * 观看记录：按最近播放时间倒序（SortBy=DatePlayed，Emby/Jellyfin
     * 同参数），含看完与看到一半的；客户端再按剧聚合。
     */
    suspend fun watchHistory(limit: Int = 100): List<MediaItem> {
        val s = requireSession()
        val raw = requestRaw("GET",
            "/Users/${s.userId}/Items?Recursive=true" +
            "&IncludeItemTypes=Movie,Episode,Video" +
            "&SortBy=DatePlayed&SortOrder=Descending" +
            "&Limit=$limit&Fields=Overview&EnableUserData=true" +
            "&EnableImageTypes=Primary,Backdrop,Thumb")
        return tagItems(Parser.parseItems(raw))
    }

    suspend fun resumeItems(limit: Int = 20): List<MediaItem> {
        val s = requireSession()
        val raw = requestRaw("GET",
            "/Users/${s.userId}/Items/Resume?Limit=$limit&Recursive=true&Fields=Overview&MediaTypes=Video&EnableImageTypes=Primary,Backdrop,Thumb")
        return tagItems(Parser.parseItems(raw))
    }

    /**
     * NextUp「接下来」：每部在追的剧下一集待看的集。
     * 不带 MediaSources 瘦身（起播提速）：首页点集进详情选集播放。
     */
    suspend fun nextUp(limit: Int = 20): List<MediaItem> {
        val s = requireSession()
        val raw = requestRaw("GET",
            "/Shows/NextUp?UserId=${s.userId}&Limit=$limit" +
            "&Fields=Overview&EnableUserData=true&EnableImageTypes=Primary,Backdrop,Thumb")
        return tagItems(Parser.parseItems(raw))
    }

    suspend fun latestItems(parentId: String?, limit: Int = 20): List<MediaItem> {
        val s = requireSession()
        val parent = if (parentId != null) "&ParentId=$parentId" else ""
        // Latest 在 Emby 返回顶层数组 [{...}]，不是 {Items:[...]}
        val raw = requestRaw("GET",
            "/Users/${s.userId}/Items/Latest?Limit=$limit$parent" +
            "&Fields=Overview&EnableUserData=true&EnableImageTypes=Primary,Backdrop,Thumb")
        return tagItems(Parser.parseItems(raw))
    }

    /** 首页收藏行：已收藏的电影/剧集/视频/合集（单集收藏不单独成行）。 */
    suspend fun favoriteItems(limit: Int = 20): List<MediaItem> {
        val s = requireSession()
        val raw = requestRaw("GET",
            "/Users/${s.userId}/Items?Recursive=true&IsFavorite=true" +
            "&IncludeItemTypes=Movie,Series,Video,BoxSet&SortBy=SortName&SortOrder=Ascending" +
            "&Limit=$limit&Fields=Overview,ChildCount&EnableUserData=true" +
            "&EnableImageTypes=Primary,Backdrop,Thumb")
        return tagItems(Parser.parseItems(raw))
    }

    /**
     * 全部合集（BoxSet）：首页「合集」板块用，聚合时各服务器
     * 分别拉再交错合并（条目带 serverKey，卡片显示来源角标）。
     * 服务器没有合集（或不支持该类型查询）时返回空列表，
     * 首页不显示合集板块、不报错，不拖垮其它板块。
     */
    suspend fun collections(limit: Int = 60): List<MediaItem> {
        val s = session ?: return emptyList()
        val raw = runCatching {
            requestRaw("GET", "/Users/${s.userId}/Items?" +
                CollectionLogic.toQueryString(
                    CollectionLogic.collectionsQueryParams(limit)))
        }.getOrNull() ?: return emptyList()
        return CollectionLogic.cleanCollections(
            tagItems(Parser.parseItems(raw)))
    }

    /**
     * 合集内含条目：按 ParentId 查直接子条目（电影/剧集/视频/
     * 单集/嵌套合集），客户端按年份升序整理后展示。
     * 空合集返回空列表，详情页显示空提示不报错。
     */
    suspend fun collectionChildren(collectionId: String):
            List<MediaItem> {
        val s = requireSession()
        val raw = requestRaw("GET", "/Users/${s.userId}/Items?" +
            CollectionLogic.toQueryString(
                CollectionLogic.childrenQueryParams(collectionId)))
        return CollectionLogic.sortChildren(
            tagItems(Parser.parseItems(raw)))
    }

    /**
     * 首页随机推荐 / 精选轮播池：服务器 SortBy=Random 随机排序，
     * 每次进首页换一批。服务器不支持该排序时由调用方兜底隐藏板块。
     */
    suspend fun randomItems(limit: Int = 24): List<MediaItem> {
        val s = requireSession()
        val raw = requestRaw("GET",
            "/Users/${s.userId}/Items?Recursive=true" +
            "&IncludeItemTypes=Movie,Series,Video&SortBy=Random" +
            "&Limit=$limit&Fields=Overview&EnableUserData=true" +
            "&EnableImageTypes=Primary,Backdrop,Thumb")
        return tagItems(Parser.parseItems(raw))
    }

    /**
     * 某媒体库未看数：Recursive 计数（电影/视频 + 未看单集），
     * 只取 TotalRecordCount、Limit=1 不拉条目。响应没给总数时返回 null，
     * 界面就不显示未看数，不拿本页条数冒充。
     */
    suspend fun libraryUnplayedCount(parentId: String): Int? {
        val s = requireSession()
        val raw = requestRaw("GET",
            "/Users/${s.userId}/Items?ParentId=$parentId&Recursive=true" +
            "&IncludeItemTypes=Movie,Episode,Video&IsPlayed=false" +
            "&Limit=1&EnableTotalRecordCount=true&EnableUserData=true")
        val obj = raw as? JSONObject ?: return null
        return if (obj.has("TotalRecordCount")) obj.optInt("TotalRecordCount") else null
    }

    /** 同类型条目（详情页类型标签点按）：Genres 参数 Emby/Jellyfin 同义。 */
    suspend fun genreItems(genre: String, limit: Int = 100): List<MediaItem> {
        val s = requireSession()
        val g = URLEncoder.encode(genre.trim(), "UTF-8")
        val raw = requestRaw("GET",
            "/Users/${s.userId}/Items?Recursive=true&Genres=$g" +
            "&IncludeItemTypes=Movie,Series,Video" +
            "&SortBy=CommunityRating,SortName&SortOrder=Descending,Ascending" +
            "&Limit=$limit&Fields=Overview&EnableUserData=true" +
            "&EnableImageTypes=Primary,Backdrop,Thumb")
        return tagItems(Parser.parseItems(raw))
    }

    suspend fun items(parentId: String, limit: Int = 100, startIndex: Int = 0): List<MediaItem> =
        itemsPage(parentId, LibraryQuery(), startIndex, limit).items

    /**
     * 媒体库分页查询：StartIndex/Limit 分页，SortBy/SortOrder 排序，
     * IsPlayed/IsFavorite/Years 筛选；返回条目与 TotalRecordCount 总数。
     */
    suspend fun itemsPage(parentId: String, query: LibraryQuery,
                          startIndex: Int = 0,
                          limit: Int = LibraryPaging.PAGE_SIZE): ItemsPage {
        val s = requireSession()
        val raw = requestRaw("GET",
            "/Users/${s.userId}/Items?" + query.toQueryString(parentId, startIndex, limit))
        return tagPage(Parser.parseItemsPage(raw, startIndex))
    }

    /**
     * 媒体库里有哪些年份（供年份筛选 Chip）。走服务器 Filters 接口；
     * 服务器不支持/失败时返回空，界面就不显示年份行，不阻断浏览。
     */
    suspend fun libraryYears(parentId: String): List<Int> {
        val s = requireSession()
        val raw = runCatching {
            requestRaw("GET",
                "/Items/Filters?UserId=${s.userId}&ParentId=$parentId&Recursive=true" +
                "&IncludeItemTypes=Movie,Series,Video")
        }.getOrNull() ?: return emptyList()
        return Parser.parseYears(raw)
    }

    /** 当前服务器是否 Jellyfin（Trickplay 等 Jellyfin 独有能力判定）。 */
    val isJellyfin: Boolean get() = session?.kind == ServerKind.JELLYFIN

    suspend fun itemDetail(itemId: String): MediaItem {
        val s = requireSession()
        // Trickplay 是 Jellyfin 独有 Fields 值，Emby 不带，避免未知枚举报错
        val trickplayField = if (s.kind == ServerKind.JELLYFIN) ",Trickplay" else ""
        val json = request("GET",
            "/Users/${s.userId}/Items/$itemId" +
            "?Fields=Overview,MediaSources,People,Genres,Chapters,ChildCount,Path$trickplayField" +
            "&EnableUserData=true")
        return tagItems(listOf(parseItem(json))).first()
    }

    /**
     * 服务器媒体片段（片头/片尾标记）：Jellyfin 官方
     * GET /MediaSegments/{itemId}；Emby 需装对应插件才有此接口，
     * 没有时返回空，跳过判定自动回退章节标记/手动秒数，不报错。
     */
    suspend fun mediaSegments(itemId: String): List<MediaSegment> {
        val raw = runCatching {
            requestRaw("GET", "/MediaSegments/$itemId")
        }.getOrNull() ?: return emptyList()
        return Parser.parseMediaSegments(raw)
    }

    /** 电视剧的季列表（按季号排序，特别篇季号 0 在最前）。 */
    suspend fun seasons(seriesId: String): List<MediaItem> {
        val s = requireSession()
        val raw = requestRaw("GET",
            "/Shows/$seriesId/Seasons?UserId=${s.userId}&Fields=Overview")
        return tagItems(Parser.parseItems(raw))
            .sortedBy { it.indexNumber ?: Int.MAX_VALUE }
    }

    /**
     * 电视剧的集列表；seasonId 为 null 时返回全部季的集（详情页一次拉全，
     * 本地按季分组并定位续播集）。带 MediaSources 以便点集直接播放选版本。
     */
    suspend fun episodes(seriesId: String, seasonId: String? = null): List<MediaItem> {
        val s = requireSession()
        val season = if (seasonId != null) "&SeasonId=$seasonId" else ""
        val raw = requestRaw("GET",
            "/Shows/$seriesId/Episodes?UserId=${s.userId}$season" +
            "&Fields=Overview,MediaSources,Chapters,Path" +
            (if (s.kind == ServerKind.JELLYFIN) ",Trickplay" else "") +
            "&EnableUserData=true&ImageTypeLimit=1")
        return SeriesLogic.sortedEpisodes(tagItems(Parser.parseItems(raw)))
    }

    /**
     * 搜索条目（分页）：电影/电视剧/合集/单集/视频，保服务器相关度顺序，
     * 返回条目与总数供「加载更多」判断。分组在 SearchLogic 里做。
     */
    suspend fun searchPage(term: String, startIndex: Int = 0,
                           limit: Int = SearchLogic.PAGE_SIZE): ItemsPage {
        val s = requireSession()
        val q = URLEncoder.encode(term.trim(), "UTF-8")
        val raw = requestRaw("GET",
            "/Users/${s.userId}/Items?SearchTerm=$q&Recursive=true" +
            "&IncludeItemTypes=Movie,Series,BoxSet,Episode,Video" +
            "&StartIndex=${startIndex.coerceAtLeast(0)}&Limit=${limit.coerceAtLeast(1)}" +
            "&EnableTotalRecordCount=true&EnableUserData=true" +
            "&ImageTypeLimit=1&Fields=Overview,ChildCount")
        return tagPage(Parser.parseItemsPage(raw, startIndex))
    }

    /** 搜索第一页条目（兼容旧调用）。 */
    suspend fun search(term: String, limit: Int = SearchLogic.PAGE_SIZE): List<MediaItem> =
        searchPage(term, 0, limit).items

    /**
     * 搜索第一页（合并版）：服务器 SearchTerm 结果 + 本地候选池
     * 包含/模糊/拼音匹配，按匹配度排序去重。
     * 背景：服务器对中文标题基本只做前缀匹配，搜「虫子」找不到
     * 「爆笑虫子」，本地池兜底补上。候选池拉取失败时退化为纯服务器结果。
     * 分页信息仍按服务器口径，「加载更多」继续翻服务器结果。
     */
    suspend fun searchFirstPage(term: String): SearchFetch {
        val page = searchPage(term, 0)
        val pool = runCatching { searchItemPool() }.getOrDefault(emptyList())
        val merged = SearchMatchLogic.mergeResults(page.items, pool, term)
        val serverIds = page.items.mapTo(mutableSetOf()) { it.id }
        return SearchFetch(
            items = merged,
            serverTotal = page.totalRecordCount,
            nextStart = page.startIndex + page.items.size,
            lastPageSize = page.items.size,
            localExtraCount = merged.count { it.id !in serverIds },
        )
    }

    /**
     * 本地候选池：电影/电视剧/合集/视频全量标题（上限 3000 部，字段从简），
     * 单集数量太大不进池（单集仍靠服务器搜索）。5 分钟缓存。
     */
    private suspend fun searchItemPool(): List<MediaItem> {
        val now = System.currentTimeMillis()
        if (itemPool.isNotEmpty() && now - itemPoolAt < POOL_TTL_MS) return itemPool
        val s = requireSession()
        val raw = requestRaw("GET",
            "/Users/${s.userId}/Items?Recursive=true" +
            "&IncludeItemTypes=Movie,Series,BoxSet,Video&SortBy=SortName" +
            "&SortOrder=Ascending&Limit=$POOL_LIMIT" +
            "&EnableUserData=true&ImageTypeLimit=1")
        val pool = tagItems(Parser.parseItems(raw))
        if (pool.isNotEmpty()) {
            itemPool = pool
            itemPoolAt = now
        }
        return pool
    }

    /** 本地人物池：全部演职员（上限 2000 人），5 分钟缓存。 */
    private suspend fun searchPeoplePool(): List<Person> {
        val now = System.currentTimeMillis()
        if (peoplePool.isNotEmpty() && now - peoplePoolAt < POOL_TTL_MS) {
            return peoplePool
        }
        val s = requireSession()
        val raw = requestRaw("GET",
            "/Persons?UserId=${s.userId}&Limit=$PEOPLE_POOL_LIMIT" +
            "&EnableImageTypes=Primary&ImageTypeLimit=1")
        val pool = tagPeople(Parser.parsePersons(raw))
        if (pool.isNotEmpty()) {
            peoplePool = pool
            peoplePoolAt = now
        }
        return pool
    }

    /**
     * 搜索演职员（人物）：Emby/Jellyfin 均为 GET /Persons?SearchTerm=。
     * 与条目搜索分开请求，人物接口失败时界面只少演职员组、不整页报错。
     */
    suspend fun searchPeople(term: String,
                             limit: Int = SearchLogic.PEOPLE_LIMIT): List<Person> {
        val s = requireSession()
        val q = URLEncoder.encode(term.trim(), "UTF-8")
        val raw = requestRaw("GET",
            "/Persons?SearchTerm=$q&UserId=${s.userId}" +
            "&Limit=${limit.coerceAtLeast(1)}&EnableImageTypes=Primary&ImageTypeLimit=1")
        val serverPeople = tagPeople(Parser.parsePersons(raw))
        // 人物名同样有前缀匹配问题（搜「京」找不到「吴京」），本地池兜底
        val pool = runCatching { searchPeoplePool() }.getOrDefault(emptyList())
        return SearchMatchLogic.mergePeople(serverPeople, pool, term)
    }

    /**
     * 输入联想（SearchHints）：Emby/Jellyfin 均为 GET /Search/Hints。
     * 只取媒体与人物联想，不要类型/制片厂；失败由调用方兜底为空。
     */
    suspend fun searchHints(term: String,
                            limit: Int = SearchLogic.HINT_LIMIT): List<SearchHint> {
        val s = requireSession()
        val q = URLEncoder.encode(term.trim(), "UTF-8")
        val raw = requestRaw("GET",
            "/Search/Hints?SearchTerm=$q&UserId=${s.userId}" +
            "&Limit=${limit.coerceAtLeast(1)}" +
            "&IncludeItemTypes=Movie,Series,BoxSet,Episode,Video" +
            "&IncludePeople=true&IncludeMedia=true" +
            "&IncludeGenres=false&IncludeStudios=false&IncludeArtists=false")
        return SearchLogic.dedupeHints(Parser.parseSearchHints(raw), term)
    }

    /**
     * 人物作品列表（分页）：按 PersonIds 过滤的电影/电视剧/视频，
     * 年份降序（新作在前）；单集不单独出现，一部剧一张卡。
     */
    suspend fun personItems(personId: String, startIndex: Int = 0,
                            limit: Int = LibraryPaging.PAGE_SIZE): ItemsPage {
        val s = requireSession()
        val raw = requestRaw("GET",
            "/Users/${s.userId}/Items?PersonIds=$personId&Recursive=true" +
            "&IncludeItemTypes=Movie,Series,Video" +
            "&SortBy=ProductionYear,SortName&SortOrder=Descending" +
            "&StartIndex=${startIndex.coerceAtLeast(0)}&Limit=${limit.coerceAtLeast(1)}" +
            "&EnableTotalRecordCount=true&EnableUserData=true" +
            "&ImageTypeLimit=1&Fields=Overview")
        return tagPage(Parser.parseItemsPage(raw, startIndex))
    }

    /** 人物详情（简介/头像）：拿不到返回 null，作品页只少简介不报错。 */
    suspend fun personDetail(personId: String): MediaItem? {
        val s = session ?: return null
        return runCatching {
            val json = request("GET",
                "/Users/${s.userId}/Items/$personId?Fields=Overview")
            tagItems(listOf(parseItem(json))).first()
                .takeIf { it.id.isNotBlank() }
        }.getOrNull()
    }

    /**
     * 相似推荐：Emby/Jellyfin 均为 GET /Items/{id}/Similar（UserId 走查询参数）。
     * 失败由调用方兜底为空列表，不阻断详情页。
     */
    suspend fun similarItems(itemId: String, limit: Int = 20): List<MediaItem> {
        val s = requireSession()
        val raw = requestRaw("GET",
            "/Items/$itemId/Similar?UserId=${s.userId}&Limit=$limit" +
            "&Fields=Overview&EnableUserData=true&ImageTypeLimit=1")
        return DetailLogic.filterSimilar(tagItems(Parser.parseItems(raw)), itemId, limit)
    }

    /** 收藏切换：POST 收藏 / DELETE 取消，返回服务器确认后的收藏状态。 */
    suspend fun setFavorite(itemId: String, favorite: Boolean): Boolean {
        val s = requireSession()
        val json = request(if (favorite) "POST" else "DELETE",
            "/Users/${s.userId}/FavoriteItems/$itemId")
        // 响应是 UserDataDto；字段缺失时以请求目标为准
        return if (json.has("IsFavorite")) json.optBoolean("IsFavorite") else favorite
    }

    /** 已看切换：POST 标已看 / DELETE 取消，返回服务器确认后的已看状态。 */
    suspend fun setPlayed(itemId: String, played: Boolean): Boolean {
        val s = requireSession()
        val json = request(if (played) "POST" else "DELETE",
            "/Users/${s.userId}/PlayedItems/$itemId")
        return if (json.has("Played")) json.optBoolean("Played") else played
    }

    /**
     * 从继续观看移除：清服务器续播进度。
     * 先 POST UserData 位置清零 + HideFromResume（Emby 隐藏标记，
     * 保留已看/收藏；Jellyfin 忽略未知字段只清位置），
     * 失败再 DELETE PlayedItems 兜底（重置该条目用户数据）。
     * 返回服务器是否确认清除；false 时调用方本机隐藏兜底。
     */
    suspend fun clearResumeProgress(itemId: String): Boolean {
        val s = requireSession()
        val body = JSONObject()
            .put("PlaybackPositionTicks", 0)
            .put("Played", false)
            .put("HideFromResume", true)
        val posted = runCatching {
            request("POST", "/Users/${s.userId}/Items/$itemId/UserData", body)
        }.isSuccess
        if (posted) return true
        return runCatching { setPlayed(itemId, false) }.isSuccess
    }

    // ---- 音乐（Emby/Jellyfin 同路径同参数，逐项核对）----
    // 浏览走 Items 查询 IncludeItemTypes=MusicAlbum/MusicArtist/Audio/Playlist；
    // 专辑曲目 ParentId=专辑 id；艺术家专辑 ArtistIds 过滤（两边都认）；
    // 歌单曲目 /Playlists/{id}/Items；音频直连 /Audio/{id}/stream?Static=true
    // 原文件不转码（FLAC 等无损直出）；歌词 Jellyfin /Audio/{id}/Lyrics、
    // Emby /Items/{id}/Lyrics（需歌词插件），两边都试、没有返回空不报错。
    // Jellyfin 未真机验证（无 Jellyfin 音乐服务器），按官方 API 文档核对。

    /** 某音乐库内一页条目（专辑/艺术家/歌曲/歌单），按名称排序分页。 */
    suspend fun musicItems(libraryId: String, tab: MusicTab,
                           startIndex: Int = 0, limit: Int = 200): ItemsPage {
        val s = requireSession()
        val raw = requestRaw("GET",
            "/Users/${s.userId}/Items?ParentId=$libraryId&Recursive=true" +
            "&IncludeItemTypes=${tab.itemType}&SortBy=SortName&SortOrder=Ascending" +
            "&StartIndex=$startIndex&Limit=$limit&EnableTotalRecordCount=true" +
            "&EnableUserData=true&ImageTypeLimit=1" +
            "&Fields=Overview,Genres,ChildCount")
        return tagPage(Parser.parseItemsPage(raw, startIndex))
    }

    /** 专辑曲目（按碟号/曲号排好）；带 MediaSources 看编码/无损标识。 */
    suspend fun albumTracks(albumId: String): List<MediaItem> {
        val s = requireSession()
        val raw = requestRaw("GET",
            "/Users/${s.userId}/Items?ParentId=$albumId&Recursive=true" +
            "&IncludeItemTypes=Audio&SortBy=ParentIndexNumber,IndexNumber" +
            "&SortOrder=Ascending&EnableUserData=true&ImageTypeLimit=1" +
            "&Fields=Overview,MediaSources")
        return MusicLogic.sortTracks(tagItems(Parser.parseItems(raw)))
    }

    /** 艺术家的专辑（ArtistIds 过滤，Emby/Jellyfin 都认）。
     *  限量 200：合辑/未知艺术家可能挂着全库专辑，不限量一次
     *  拉回会在低内存盒子上解析到 OOM 闪退。 */
    suspend fun artistAlbums(artistId: String, limit: Int = 200): List<MediaItem> {
        val s = requireSession()
        val raw = requestRaw("GET",
            "/Users/${s.userId}/Items?Recursive=true&ArtistIds=$artistId" +
            "&IncludeItemTypes=MusicAlbum&SortBy=ProductionYear,SortName" +
            "&SortOrder=Ascending&Limit=$limit" +
            "&EnableUserData=true&ImageTypeLimit=1" +
            "&Fields=Overview,Genres,ChildCount")
        return tagItems(Parser.parseItems(raw))
    }

    /** 艺术家的歌曲（热门/全部入口，限量防大艺术家一次拉爆）。 */
    suspend fun artistTracks(artistId: String, limit: Int = 200): List<MediaItem> {
        val s = requireSession()
        val raw = requestRaw("GET",
            "/Users/${s.userId}/Items?Recursive=true&ArtistIds=$artistId" +
            "&IncludeItemTypes=Audio&SortBy=SortName&SortOrder=Ascending" +
            "&Limit=$limit&EnableUserData=true&ImageTypeLimit=1" +
            "&Fields=Overview,MediaSources")
        return tagItems(Parser.parseItems(raw))
    }

    /** 歌单曲目（保歌单内顺序，不重排）。 */
    suspend fun playlistTracks(playlistId: String): List<MediaItem> {
        val s = requireSession()
        val raw = requestRaw("GET",
            "/Playlists/$playlistId/Items?UserId=${s.userId}" +
            "&EnableUserData=true&ImageTypeLimit=1&Fields=Overview,MediaSources")
        return tagItems(Parser.parseItems(raw))
    }

    /** 音频直连地址：原文件不转码，FLAC/APE/WAV 等无损直出。 */
    fun audioStreamUrl(itemId: String): String {
        val s = requireSession()
        val apiKey = if (s.kind == ServerKind.JELLYFIN)
            "&ApiKey=${s.accessToken}" else ""
        return "${s.serverUrl}/Audio/$itemId/stream?Static=true" +
            "&DeviceId=$deviceId&api_key=${s.accessToken}$apiKey"
    }

    /**
     * 歌词：Jellyfin 官方 /Audio/{id}/Lyrics 返回 {Lyrics:[{Text,Start}]}；
     * Emby 歌词插件 /Items/{id}/Lyrics 同形态。两个都试，没有返回空。
     */
    suspend fun lyrics(itemId: String): List<LyricLine> {
        for (path in listOf("/Audio/$itemId/Lyrics", "/Items/$itemId/Lyrics")) {
            val raw = runCatching { requestRaw("GET", path) }.getOrNull()
                ?: continue
            val lines = Parser.parseLyrics(raw)
            if (lines.isNotEmpty()) return lines
        }
        return emptyList()
    }

    fun imageUrl(item: MediaItem, type: String = "Primary", maxWidth: Int = 400): String? {
        val s = session ?: return null
        val tag = when (type) {
            "Backdrop" -> item.backdropImageTag
            "Primary" -> item.primaryImageTag
            else -> null // Thumb 等没有对应 tag，不乱带 Primary 的 tag
        }
        val tagPart = if (tag != null) "&tag=$tag" else ""
        return "${s.serverUrl}/Items/${item.id}/Images/$type?maxWidth=$maxWidth&quality=90$tagPart"
    }

    /**
     * 横版图地址（继续观看/接下来/轮播用）：单集用剧照 Thumb，
     * 电影/剧集用 Backdrop，没背景图时回退竖海报 Primary 裁切。
     */
    fun wideImageUrl(item: MediaItem, maxWidth: Int = 720): String? = when {
        item.type == "Episode" -> imageUrl(item, "Thumb", maxWidth)
        item.backdropImageTag != null -> imageUrl(item, "Backdrop", maxWidth)
        else -> imageUrl(item, "Primary", maxWidth)
    }

    /**
     * 媒体库封面图地址（服务器上给该库设的图）：优先横版 Backdrop，
     * 其次 Primary；两个 tag 都没有返回 null，界面显示文字占位，
     * 不发注定 404 的请求。鉴权方式与海报一致（不带 token、带 tag）。
     */
    fun libraryImageUrl(library: LibraryView, maxWidth: Int = 480): String? {
        val s = session ?: return null
        val (type, tag) = when {
            library.backdropImageTag != null -> "Backdrop" to library.backdropImageTag
            library.primaryImageTag != null -> "Primary" to library.primaryImageTag
            else -> return null
        }
        return "${s.serverUrl}/Items/${library.id}/Images/$type" +
            "?maxWidth=$maxWidth&quality=90&tag=$tag"
    }

    /**
     * 章节缩略图地址：/Items/{id}/Images/Chapter/{index}
     * （Emby/Jellyfin 同路径；服务器没生成章节图时加载失败，
     * 界面显示占位块，章节名/时间照常可点跳转）。
     */
    fun chapterImageUrl(itemId: String, chapterIndex: Int,
                        imageTag: String?, maxWidth: Int = 320): String? {
        val s = session ?: return null
        val tagPart = imageTag?.let { "&tag=$it" } ?: ""
        return "${s.serverUrl}/Items/$itemId/Images/Chapter/$chapterIndex" +
            "?maxWidth=$maxWidth&quality=85$tagPart"
    }

    /**
     * Trickplay 图集地址：GET /Videos/{id}/Trickplay/{width}/{index}.jpg
     * （Jellyfin 官方接口，带 MediaSourceId 选版本、api_key 鉴权，
     * 与直连地址同方式）。界面按 TrickplayLogic 坐标裁切图集一格。
     */
    fun trickplayTileUrl(itemId: String, info: TrickplayInfo,
                         tileIndex: Int): String? {
        val s = session ?: return null
        if (s.kind != ServerKind.JELLYFIN || !info.isUsable) return null
        return "${s.serverUrl}/Videos/$itemId/Trickplay/${info.width}/" +
            "$tileIndex.jpg?MediaSourceId=${info.mediaSourceId}" +
            "&api_key=${s.accessToken}"
    }

    /** 演职员头像地址；无头像 tag 时也给地址，服务器无图则加载失败显示占位。 */
    fun personImageUrl(person: Person, maxWidth: Int = 240): String? {
        val s = session ?: return null
        if (person.id.isBlank()) return null
        val tagPart = person.primaryImageTag?.let { "&tag=$it" } ?: ""
        return "${s.serverUrl}/Items/${person.id}/Images/Primary" +
            "?maxWidth=$maxWidth&quality=90$tagPart"
    }

    /** 直连（Direct Play）地址：原文件，不转码。带 api_key 供投屏/外部设备使用。 */
    fun directStreamUrl(itemId: String, mediaSourceId: String?,
                        playSessionId: String? = null): String {
        val s = requireSession()
        val ms = if (mediaSourceId != null) "&MediaSourceId=$mediaSourceId" else ""
        val ps = if (playSessionId != null) "&PlaySessionId=$playSessionId" else ""
        // api_key 两边都认；Jellyfin 再带 ApiKey 保险（投屏/外部设备用）
        val apiKey = if (s.kind == ServerKind.JELLYFIN)
            "&ApiKey=${s.accessToken}" else ""
        return "${s.serverUrl}/Videos/$itemId/stream?Static=true$ms$ps" +
            "&DeviceId=$deviceId&api_key=${s.accessToken}$apiKey"
    }

    /**
     * 服务器外挂字幕下载地址（Emby/Jellyfin 同路径）：
     * /Videos/{itemId}/{mediaSourceId}/Subtitles/{index}/Stream.{format}
     * 格式由 codec 决定（srt/ass/vtt/smi），图形字幕返回 null。
     * 带 api_key，mpv sub-add 与 DV 下载解析都能直接用。
     */
    fun externalSubtitleUrl(itemId: String, mediaSourceId: String?,
                            stream: MediaStream): String? {
        val s = session ?: return null
        val format = ExternalSubtitleLogic.streamFormat(stream.codec) ?: return null
        val sourceId = mediaSourceId ?: return null
        return "${s.serverUrl}/Videos/$itemId/$sourceId/Subtitles/" +
            "${stream.index}/Stream.$format?api_key=${s.accessToken}"
    }

    /** 下载文本（外挂字幕解析用，带鉴权头）；失败返回 null 不阻断播放。 */
    suspend fun downloadText(url: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            val s = session
            val builder = Request.Builder().url(url)
                .header("User-Agent", userAgent)
            if (s != null) {
                builder.header("X-Emby-Token", s.accessToken)
                builder.header("X-Emby-Authorization", authHeader(s.accessToken))
                builder.header("Authorization", authHeader(s.accessToken))
            }
            http.newCall(builder.build()).execute().use { response ->
                if (!response.isSuccessful) null
                else response.body?.bytes()?.let { decodeSubtitleBytes(it) }
            }
        }.getOrNull()
    }

    /** 字幕文件常见 UTF-8/GBK 混杂：UTF-8 严格解码失败回退 GBK。 */
    fun decodeSubtitleBytes(bytes: ByteArray): String {
        val utf8 = runCatching {
                java.nio.charset.Charset.forName("UTF-8").newDecoder()
                    .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
                    .decode(java.nio.ByteBuffer.wrap(bytes)).toString()
            }.getOrNull()
        if (utf8 != null) return utf8.removePrefix("\uFEFF")
        return runCatching { String(bytes, charset("GBK")) }
                .getOrDefault(String(bytes, Charsets.UTF_8))
    }

    data class PlaybackNegotiation(
        val playSessionId: String,
        val mediaSourceId: String?,
        /** 服务器返回的转码地址（已补全为绝对地址）；直连协商时为 null。 */
        val transcodingUrl: String? = null,
        val supportsDirectPlay: Boolean = true,
        val supportsTranscoding: Boolean = false,
    )

    /**
     * 播放协商：
     * 播放前先 POST PlaybackInfo 拿服务器分配的 PlaySessionId，再带它请求直连流
     * 并用同一 ID 上报进度；跳过协商时服务器可能不认会话、进度/续播对不上。
     * 直连失败回退时 forceTranscode=true：明确禁用直连/直通、启用 HLS 转码，
     * 读取 MediaSources[].TranscodingUrl（Emby/Jellyfin 同字段）。
     * 直连协商失败返回 null，调用方回退到无协商直连（不阻断播放）；
     * 转码协商失败同样返回 null，调用方显示错误而不是假装已回退。
     */
    // PlaybackInfo 预取缓存（60 秒时效）：详情页/选集页提前协商，
    // 点播放直接命中，省一趟往返；过期失效重取，转码协商不走缓存
    private data class CachedNegotiation(
        val value: PlaybackNegotiation, val atMs: Long)
    private val negotiationCache =
        java.util.concurrent.ConcurrentHashMap<String, CachedNegotiation>()

    /** 预取播放协商（详情页打开时调用，失败静默）。 */
    suspend fun prefetchPlayback(itemId: String, mediaSourceId: String?) {
        runCatching { negotiatePlayback(itemId, mediaSourceId) }
    }

    suspend fun negotiatePlayback(itemId: String, mediaSourceId: String?,
                                  forceTranscode: Boolean = false,
                                  maxBitrateMbps: Int = 0):
            PlaybackNegotiation? {
        val s = session ?: return null
        val cacheKey = "$itemId|${mediaSourceId ?: ""}|$maxBitrateMbps"
        if (!forceTranscode) {
            negotiationCache[cacheKey]?.let { cached ->
                if (System.currentTimeMillis() - cached.atMs <
                    NEGOTIATION_TTL_MS) return cached.value
                negotiationCache.remove(cacheKey)
            }
        }
        val result = runCatching {
            // 码率上限：选了档位按档位；直连失败回退转码未选档
            // 时沿用 20 Mbps 兜底；原画直连给极大值不限制
            val effectiveMbps = when {
                maxBitrateMbps > 0 -> maxBitrateMbps
                forceTranscode -> 20
                else -> 0
            }
            val maxBitrate = QualityLogic.maxStreamingBitrate(effectiveMbps)
            val body = JSONObject()
                .put("UserId", s.userId)
                .put("SubtitleStreamIndex", -1)
                .put("MaxStreamingBitrate", maxBitrate)
                .put("EnableDirectPlay", !forceTranscode)
                .put("EnableDirectStream", !forceTranscode)
                .put("EnableTranscoding", forceTranscode)
                .put("AllowVideoStreamCopy", !forceTranscode)
                .put("AllowAudioStreamCopy", !forceTranscode)
                .put("AutoOpenLiveStream", true)
            if (mediaSourceId != null) body.put("MediaSourceId", mediaSourceId)
            val profile = JSONObject()
                .put("Name", "LumePlayer")
                .put("MaxStreamingBitrate", maxBitrate)
                .put("MaxStaticBitrate", maxBitrate)
                .put("DirectPlayProfiles", if (forceTranscode) JSONArray()
                    else JSONArray().put(JSONObject().put("Type", "Video")))
                .put("TranscodingProfiles", if (!forceTranscode) JSONArray()
                    else JSONArray().put(JSONObject()
                        .put("Container", "ts")
                        .put("Type", "Video")
                        .put("Protocol", "hls")
                        .put("VideoCodec", "h264")
                        .put("AudioCodec", "aac")
                        .put("Context", "Streaming")
                        .put("MaxAudioChannels", "6")
                        .put("MinSegments", 1)
                        .put("BreakOnNonKeyFrames", true)))
                .put("SubtitleProfiles", JSONArray().put(JSONObject()
                    .put("Format", "vtt").put("Method", "External")))
                .put("CodecProfiles", JSONArray())
                .put("ContainerProfiles", JSONArray())
            body.put("DeviceProfile", profile)
            val params = "?UserId=${s.userId}&SubtitleStreamIndex=-1" +
                (if (mediaSourceId != null) "&MediaSourceId=$mediaSourceId" else "")
            val json = request("POST", "/Items/$itemId/PlaybackInfo$params", body)
            Parser.parsePlaybackNegotiation(
                json, mediaSourceId, s.serverUrl)
        }.getOrNull()
        if (!forceTranscode && result != null) {
            negotiationCache[cacheKey] =
                CachedNegotiation(result, System.currentTimeMillis())
        }
        return result
    }

    fun streamHeaders(): Map<String, String> {
        val s = requireSession()
        return mapOf(
            "X-Emby-Token" to s.accessToken,
            "X-Emby-Authorization" to authHeader(s.accessToken),
            "Authorization" to authHeader(s.accessToken),
            "User-Agent" to userAgent,
        )
    }

    // ---- 播放进度上报 ----
    suspend fun reportPlaying(itemId: String, mediaSourceId: String?, positionTicks: Long,
                              playSessionId: String, isPaused: Boolean = false,
                              playMethod: String = "DirectPlay") {
        request("POST", "/Sessions/Playing", playbackBody(
            itemId, mediaSourceId, positionTicks, playSessionId, isPaused,
            playMethod))
    }

    suspend fun reportProgress(itemId: String, mediaSourceId: String?, positionTicks: Long,
                               playSessionId: String, isPaused: Boolean,
                               playMethod: String = "DirectPlay") {
        request("POST", "/Sessions/Playing/Progress",
            playbackBody(itemId, mediaSourceId, positionTicks, playSessionId,
                isPaused, playMethod))
    }

    suspend fun reportStopped(itemId: String, mediaSourceId: String?, positionTicks: Long,
                              playSessionId: String,
                              playMethod: String = "DirectPlay") {
        request("POST", "/Sessions/Playing/Stopped",
            playbackBody(itemId, mediaSourceId, positionTicks, playSessionId,
                false, playMethod))
    }

    suspend fun markPlayed(itemId: String) {
        setPlayed(itemId, true)
    }

    private fun playbackBody(itemId: String, mediaSourceId: String?, positionTicks: Long,
                             playSessionId: String, isPaused: Boolean,
                             playMethod: String): JSONObject =
        JSONObject()
            .put("ItemId", itemId)
            .put("MediaSourceId", mediaSourceId ?: itemId)
            .put("PositionTicks", positionTicks)
            .put("PlaySessionId", playSessionId)
            .put("IsPaused", isPaused)
            .put("PlayMethod", playMethod)
            .put("CanSeek", true)

    private fun requireSession(): ServerSession =
        session ?: throw ApiException(0, "尚未登录")

    /** 本连接的账号键（P1-8 聚合打标）：返回的条目/人物/媒体库都带上，
     *  界面据此显示来源、点播时找对应服务器的登录态上报进度。 */
    val accountKey: String
        get() = session?.let { ServerAccountsLogic.keyFor(it) } ?: ""

    private fun tagItems(items: List<MediaItem>): List<MediaItem> =
        if (accountKey.isEmpty()) items
        else items.map { it.copy(serverKey = accountKey,
            people = it.people.map { person ->
                person.copy(serverKey = accountKey) }) }

    private fun tagPage(page: ItemsPage): ItemsPage =
        page.copy(items = tagItems(page.items))

    private fun tagPeople(people: List<Person>): List<Person> =
        if (accountKey.isEmpty()) people
        else people.map { it.copy(serverKey = accountKey) }

    class ApiException(val code: Int, message: String) : Exception(message)

    // ---- JSON 解析 ----
    private fun JSONArray?.toList(): List<JSONObject> =
        if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }

    object Parser {
        /** 顶层数组与 {Items:[...]} 两种形态都接受；单个条目坏了跳过，不整页失败。 */
        fun parseItems(raw: Any?): List<MediaItem> {
            val array = when (raw) {
                is JSONArray -> raw
                is JSONObject -> raw.optJSONArray("Items")
                is String -> runCatching { parseItems(org.json.JSONTokener(raw).nextValue()) }
                    .getOrDefault(emptyList()).let { return it }
                else -> null
            } ?: return emptyList()
            return (0 until array.length()).mapNotNull { i ->
                val obj = array.optJSONObject(i) ?: return@mapNotNull null
                runCatching { parseItem(obj) }.getOrNull()
                    ?.takeIf { it.id.isNotBlank() }
            }
        }

        /** 分页响应：{Items:[...], TotalRecordCount:N, StartIndex:M}；缺总数时退回本页条数。 */
        fun parseItemsPage(raw: Any?, requestedStartIndex: Int = 0): ItemsPage {
            val items = parseItems(raw)
            val obj = when (raw) {
                is JSONObject -> raw
                is String -> runCatching {
                    org.json.JSONTokener(raw).nextValue() as? JSONObject
                }.getOrNull()
                else -> null
            }
            val total = obj?.optInt("TotalRecordCount")?.takeIf { obj.has("TotalRecordCount") }
                ?: items.size
            val start = obj?.optInt("StartIndex")?.takeIf { obj.has("StartIndex") }
                ?: requestedStartIndex
            return ItemsPage(items, total, start)
        }

        /** Filters 响应里的 Years 数组（降序、去重）；形态不对返回空。 */
        fun parseYears(raw: Any?): List<Int> {
            val obj = when (raw) {
                is JSONObject -> raw
                is String -> runCatching {
                    org.json.JSONTokener(raw).nextValue() as? JSONObject
                }.getOrNull()
                else -> null
            }
            val array = obj?.optJSONArray("Years") ?: return emptyList()
            return (0 until array.length()).map { array.optInt(it) }
                .filter { it > 0 }.distinct().sortedDescending()
        }

        /**
         * PlaybackInfo 协商响应解析（纯逻辑，可单测）：按请求的
         * MediaSourceId 选源（找不到用第一个），TranscodingUrl
         * 相对地址补服务器前缀（保留反向代理路径），绝对地址原样。
         * 缺 PlaySessionId 时返回 null。
         */
        fun parsePlaybackNegotiation(raw: Any?, requestedSourceId: String?,
                                     serverUrl: String):
                PlaybackNegotiation? {
            val obj = when (raw) {
                is JSONObject -> raw
                is String -> runCatching {
                    org.json.JSONTokener(raw).nextValue() as? JSONObject
                }.getOrNull()
                else -> null
            } ?: return null
            val sessionId = obj.optString("PlaySessionId")
            if (sessionId.isBlank()) return null
            val sources = obj.optJSONArray("MediaSources")
            var selected: JSONObject? = null
            if (sources != null) {
                for (i in 0 until sources.length()) {
                    val src = sources.optJSONObject(i) ?: continue
                    if (selected == null) selected = src
                    if (requestedSourceId != null &&
                        src.optString("Id") == requestedSourceId) {
                        selected = src
                        break
                    }
                }
            }
            val transcodingPath = selected?.optString("TranscodingUrl")
                ?.ifBlank { null }
            val transcodingUrl = when {
                transcodingPath == null -> null
                transcodingPath.startsWith("http://") ||
                    transcodingPath.startsWith("https://") -> transcodingPath
                transcodingPath.startsWith("/") ->
                    serverUrl.trimEnd('/') + transcodingPath
                else -> serverUrl.trimEnd('/') + "/" + transcodingPath
            }
            return PlaybackNegotiation(
                playSessionId = sessionId,
                mediaSourceId = selected?.optString("Id")
                    ?.ifBlank { null } ?: requestedSourceId,
                transcodingUrl = transcodingUrl,
                supportsDirectPlay =
                    selected?.optBoolean("SupportsDirectPlay", true) ?: true,
                supportsTranscoding =
                    selected?.optBoolean("SupportsTranscoding", false)
                        ?: (transcodingUrl != null),
            )
        }

        /**
         * ImageBlurHashes 形如 {Primary:{图片tag:BlurHash串},Backdrop:{...}}：
         * 优先取与当前图片 tag 对应的那串，tag 对不上/没 tag 时取该类型
         * 第一串（同类型换图色调也接近）；字段缺失（多数 Emby）返回 null。
         */
        fun blurHashFor(j: JSONObject, type: String,
                                tag: String?): String? {
            val byTag = j.optJSONObject("ImageBlurHashes")
                ?.optJSONObject(type) ?: return null
            if (tag != null) byTag.optString(tag).ifBlank { null }
                ?.let { return it }
            val keys = byTag.keys()
            while (keys.hasNext()) {
                byTag.optString(keys.next()).ifBlank { null }
                    ?.let { return it }
            }
            return null
        }

        fun parseLibraries(raw: Any?): List<LibraryView> {
            val array = when (raw) {
                is JSONArray -> raw
                is JSONObject -> raw.optJSONArray("Items")
                is String -> runCatching {
                    parseLibraries(org.json.JSONTokener(raw).nextValue())
                }.getOrDefault(emptyList()).let { return it }
                else -> null
            } ?: return emptyList()
            return (0 until array.length()).mapNotNull { i ->
                val obj = array.optJSONObject(i) ?: return@mapNotNull null
                runCatching {
                    LibraryView(
                        id = obj.optString("Id"),
                        name = obj.optString("Name"),
                        collectionType = obj.optString("CollectionType")
                            .ifBlank { null },
                        primaryImageTag = obj.optJSONObject("ImageTags")
                            ?.optString("Primary")?.ifBlank { null },
                        backdropImageTag = obj.optJSONArray("BackdropImageTags")
                            ?.optString(0)?.ifBlank { null },
                        coverBlurHash = blurHashFor(obj, "Backdrop",
                            obj.optJSONArray("BackdropImageTags")
                                ?.optString(0)?.ifBlank { null })
                            ?: blurHashFor(obj, "Primary",
                                obj.optJSONObject("ImageTags")
                                    ?.optString("Primary")
                                    ?.ifBlank { null }),
                    )
                }.getOrNull()?.takeIf { it.id.isNotBlank() }
            }
        }

        fun parseItem(j: JSONObject): MediaItem = EmbyApi(null).parseItemInternal(j)

        /**
         * /System/Info/Public 响应：{ServerName, Version, ProductName}。
         * Jellyfin 的 ProductName 是 "Jellyfin Server"；Emby 是
         * "Emby Server" 或缺失。形态不对时按 Emby 处理，不抛错。
         */
        fun parsePublicInfo(raw: Any?): PublicServerInfo {
            val obj = when (raw) {
                is JSONObject -> raw
                is String -> runCatching {
                    org.json.JSONTokener(raw).nextValue() as? JSONObject
                }.getOrNull()
                else -> null
            } ?: return PublicServerInfo(ServerKind.EMBY)
            return PublicServerInfo(
                kind = ServerKind.detect(
                    obj.optString("ProductName").ifBlank { null }),
                serverName = obj.optString("ServerName").ifBlank { null },
                version = obj.optString("Version").ifBlank { null },
            )
        }

        /**
         * 人物搜索响应：{Items:[{Id,Name,Type:"Person",ImageTags:{Primary}}]}，
         * 也接受顶层数组。无 id/无名的跳过（点不进作品页）。
         */
        fun parsePersons(raw: Any?): List<Person> {
            val array = when (raw) {
                is JSONArray -> raw
                is JSONObject -> raw.optJSONArray("Items")
                is String -> runCatching {
                    parsePersons(org.json.JSONTokener(raw).nextValue())
                }.getOrDefault(emptyList()).let { return it }
                else -> null
            } ?: return emptyList()
            val api = EmbyApi(null)
            return (0 until array.length()).mapNotNull { i ->
                val obj = array.optJSONObject(i) ?: return@mapNotNull null
                runCatching { api.parsePerson(obj) }.getOrNull()
                    ?.takeIf { it.id.isNotBlank() && it.name.isNotBlank() }
            }
        }

        /**
         * 歌词响应：{Lyrics:[{Text,Start}]}（Jellyfin/Emby 插件同形态），
         * 也接受顶层数组；Start 为 ticks，无时间轴时为 0。空行保留占位
         * 不保留（跳过纯空文本），按 Start 排序。
         */
        fun parseLyrics(raw: Any?): List<LyricLine> {
            val array = when (raw) {
                is JSONArray -> raw
                is JSONObject -> raw.optJSONArray("Lyrics")
                is String -> runCatching {
                    parseLyrics(org.json.JSONTokener(raw).nextValue())
                }.getOrDefault(emptyList()).let { return it }
                else -> null
            } ?: return emptyList()
            return (0 until array.length()).mapNotNull { i ->
                val obj = array.optJSONObject(i) ?: return@mapNotNull null
                val text = obj.optString("Text")
                if (text.isBlank()) null
                else LyricLine(obj.optLong("Start"), text)
            }.sortedBy { it.startTicks }
        }

        /** 媒体片段响应：{Items:[{Type,StartTicks,EndTicks}]}，也接受顶层数组。 */
        fun parseMediaSegments(raw: Any?): List<MediaSegment> {
            val array = when (raw) {
                is JSONArray -> raw
                is JSONObject -> raw.optJSONArray("Items")
                is String -> runCatching {
                    parseMediaSegments(org.json.JSONTokener(raw).nextValue())
                }.getOrDefault(emptyList()).let { return it }
                else -> null
            } ?: return emptyList()
            return (0 until array.length()).mapNotNull { i ->
                val obj = array.optJSONObject(i) ?: return@mapNotNull null
                val type = obj.optString("Type").ifBlank { return@mapNotNull null }
                val start = obj.optLong("StartTicks")
                val end = obj.optLong("EndTicks")
                if (end <= start) null else MediaSegment(type, start, end)
            }
        }

        /**
         * 联想响应：{SearchHints:[{ItemId,Name,Type,ProductionYear}]}，
         * 也接受顶层数组；无名的跳过。
         */
        fun parseSearchHints(raw: Any?): List<SearchHint> {
            val array = when (raw) {
                is JSONArray -> raw
                is JSONObject -> raw.optJSONArray("SearchHints")
                is String -> runCatching {
                    parseSearchHints(org.json.JSONTokener(raw).nextValue())
                }.getOrDefault(emptyList()).let { return it }
                else -> null
            } ?: return emptyList()
            return (0 until array.length()).mapNotNull { i ->
                val obj = array.optJSONObject(i) ?: return@mapNotNull null
                val name = obj.optString("Name").trim()
                if (name.isBlank()) null else SearchHint(
                    name = name,
                    type = obj.optString("Type").ifBlank { null },
                    productionYear = obj.optInt("ProductionYear").takeIf { it > 0 },
                    itemId = obj.optString("ItemId").ifBlank { null }
                        ?: obj.optString("Id").ifBlank { null },
                )
            }
        }
    }

    private fun parseItem(j: JSONObject): MediaItem = parseItemInternal(j)

    /**
     * 服务器显式返回 JSON null 时，org.json 的 optString 会给出
     * 字符串 "null"；详情页拿它当图片 tag/简介/类型标签会异常。
     * 所有可空字符串统一清洗，空串与 "null" 都按缺失处理。
     */
    private fun JSONObject.cleanString(key: String): String? {
        if (!has(key) || isNull(key)) return null
        return optString(key).trim().takeIf {
            it.isNotEmpty() && !it.equals("null", ignoreCase = true)
        }
    }

    private fun JSONArray?.cleanStringAt(index: Int): String? {
        if (this == null || index !in 0 until length() ||
            isNull(index)) return null
        return optString(index).trim().takeIf {
            it.isNotEmpty() && !it.equals("null", ignoreCase = true)
        }
    }

    private fun parseItemInternal(j: JSONObject): MediaItem {
        val userData = j.optJSONObject("UserData")
        val imageTags = j.optJSONObject("ImageTags")
        val backdropTags = j.optJSONArray("BackdropImageTags")
        return MediaItem(
            id = j.cleanString("Id") ?: "",
            name = j.cleanString("Name") ?: "",
            type = j.cleanString("Type") ?: "",
            overview = j.cleanString("Overview"),
            productionYear = j.optInt("ProductionYear")
                .takeIf { it in 1..9999 },
            communityRating = j.optDouble("CommunityRating")
                .takeIf { it.isFinite() && it > 0 && it <= 100 },
            runTimeTicks = j.optLong("RunTimeTicks").takeIf { it > 0 },
            primaryImageTag = imageTags?.cleanString("Primary"),
            backdropImageTag = backdropTags.cleanStringAt(0),
            primaryBlurHash = Parser.blurHashFor(j, "Primary",
                imageTags?.cleanString("Primary")),
            backdropBlurHash = Parser.blurHashFor(j, "Backdrop",
                backdropTags.cleanStringAt(0)),
            seriesName = j.cleanString("SeriesName"),
            seriesId = j.cleanString("SeriesId"),
            seasonName = j.cleanString("SeasonName"),
            seasonId = j.cleanString("SeasonId"),
            indexNumber = j.optInt("IndexNumber").takeIf { j.has("IndexNumber") },
            parentIndexNumber = j.optInt("ParentIndexNumber").takeIf { j.has("ParentIndexNumber") },
            playbackPositionTicks = userData?.optLong("PlaybackPositionTicks") ?: 0,
            played = userData?.optBoolean("Played") ?: false,
            isFavorite = userData?.optBoolean("IsFavorite") ?: false,
            unplayedItemCount = userData?.optInt("UnplayedItemCount")
                ?.takeIf { userData.has("UnplayedItemCount") },
            playedPercentage = userData?.optDouble("PlayedPercentage")
                ?.takeIf { it.isFinite() && it > 0 }
                ?.coerceAtMost(100.0),
            mediaSources = j.optJSONArray("MediaSources").toList()
                .mapNotNull { runCatching { parseSource(it) }.getOrNull() },
            genres = parseGenres(j.optJSONArray("Genres")),
            people = j.optJSONArray("People").toList()
                .mapNotNull { runCatching { parsePerson(it) }.getOrNull() }
                .filter { it.name.isNotBlank() },
            officialRating = j.cleanString("OfficialRating"),
            chapters = parseChapters(j.optJSONArray("Chapters")),
            trickplay = parseTrickplay(j.optJSONObject("Trickplay")),
            album = j.cleanString("Album"),
            albumId = j.cleanString("AlbumId"),
            artists = parseGenres(j.optJSONArray("Artists")),
            albumArtist = j.cleanString("AlbumArtist"),
            childCount = j.optInt("ChildCount").takeIf { j.has("ChildCount") },
            lastPlayedDate = userData?.cleanString("LastPlayedDate"),
            serverPath = j.cleanString("Path"),
        )
    }

    private fun parseChapters(array: JSONArray?): List<Chapter> =
        array.toList().mapNotNull { obj ->
            runCatching {
                Chapter(
                    name = obj.cleanString("Name"),
                    startTicks = obj.optLong("StartPositionTicks"),
                    markerType = obj.cleanString("MarkerType"),
                    imageTag = obj.cleanString("ImageTag"),
                )
            }.getOrNull()
        }.filter { it.startTicks >= 0 }
            .distinctBy { it.startTicks }.sortedBy { it.startTicks }

    /**
     * Jellyfin Trickplay 字段：{媒体源id: {宽度: {Width,Height,
     * TileWidth,TileHeight,ThumbnailCount,Interval}}}，拍平为档位列表；
     * Emby 无此字段返回空，拖动预览走章节图/剧照降级。
     */
    private fun parseTrickplay(obj: JSONObject?): List<TrickplayInfo> {
        if (obj == null) return emptyList()
        val result = mutableListOf<TrickplayInfo>()
        for (sourceId in obj.keys()) {
            val byWidth = obj.optJSONObject(sourceId) ?: continue
            for (widthKey in byWidth.keys()) {
                val info = byWidth.optJSONObject(widthKey) ?: continue
                result += TrickplayInfo(
                    mediaSourceId = sourceId,
                    width = info.optInt("Width").takeIf { it > 0 }
                        ?: widthKey.toIntOrNull() ?: 0,
                    height = info.optInt("Height"),
                    tileWidth = info.optInt("TileWidth"),
                    tileHeight = info.optInt("TileHeight"),
                    thumbnailCount = info.optInt("ThumbnailCount"),
                    intervalMs = info.optLong("Interval"),
                )
            }
        }
        return result.filter { it.isUsable }
    }

    private fun parseGenres(array: JSONArray?): List<String> =
        if (array == null) emptyList()
        else (0 until array.length()).mapNotNull {
            array.cleanStringAt(it)
        }.distinct()

    private fun parsePerson(j: JSONObject): Person = Person(
        id = j.cleanString("Id") ?: "",
        name = j.cleanString("Name") ?: "",
        role = j.cleanString("Role"),
        // 人物搜索的 Type="Person" 不是职务，归一为 null 不显示
        type = j.cleanString("Type")?.takeIf { it != "Person" },
        // 详情 People 给 PrimaryImageTag，人物搜索给 ImageTags.Primary，两个都认
        primaryImageTag = j.cleanString("PrimaryImageTag")
            ?: j.optJSONObject("ImageTags")?.cleanString("Primary"),
    )

    private fun parseSource(j: JSONObject): MediaSource = MediaSource(
        id = j.cleanString("Id") ?: "",
        name = j.cleanString("Name"),
        container = j.cleanString("Container"),
        sizeBytes = j.optLong("Size").takeIf { it > 0 },
        bitrate = j.optInt("Bitrate").takeIf { it > 0 },
        runTimeTicks = j.optLong("RunTimeTicks").takeIf { it > 0 },
        isInfiniteStream = j.optBoolean("IsInfiniteStream"),
        liveStreamId = j.cleanString("LiveStreamId"),
        path = j.cleanString("Path"),
        streams = j.optJSONArray("MediaStreams").toList()
            .mapNotNull { runCatching { parseStream(it) }.getOrNull() },
    )

    private fun parseStream(j: JSONObject): MediaStream = MediaStream(
        index = j.optInt("Index"),
        type = j.cleanString("Type") ?: "",
        codec = j.cleanString("Codec"),
        language = j.cleanString("Language"),
        displayTitle = j.cleanString("DisplayTitle"),
        title = j.cleanString("Title"),
        isExternal = j.optBoolean("IsExternal"),
        isDefault = j.optBoolean("IsDefault"),
        videoRangeType = j.cleanString("VideoRangeType"),
        videoRange = j.cleanString("VideoRange"),
        dvProfile = when {
            j.has("DvProfile") && !j.isNull("DvProfile") ->
                j.optString("DvProfile").toIntOrNull() ?: j.optInt("DvProfile").takeIf { it > 0 }
            else -> null
        },
        width = j.optInt("Width").takeIf { it in 1..32768 },
        height = j.optInt("Height").takeIf { it in 1..32768 },
        rotation = j.optInt("Rotation").takeIf { it != 0 },
        channels = j.optInt("Channels").takeIf { it in 1..64 },
        bitRate = j.optInt("BitRate").takeIf { it > 0 },
        // A9：Emby/Jellyfin 同字段，平均帧率优先、真实帧率兜底
        frameRate = (j.optDouble("AverageFrameRate")
            .takeIf { it.isFinite() && it > 0 && it < 1000 }
            ?: j.optDouble("RealFrameRate")
                .takeIf { it.isFinite() && it > 0 && it < 1000 })
            ?.toFloat(),
    )
}
