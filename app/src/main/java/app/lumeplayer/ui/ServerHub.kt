package app.lumeplayer.ui

import app.lumeplayer.data.AggregateLogic
import app.lumeplayer.data.EmbyApi
import app.lumeplayer.data.LibraryView
import app.lumeplayer.data.MediaItem
import app.lumeplayer.data.Person
import app.lumeplayer.data.SavedServer
import app.lumeplayer.data.ServerAccountsLogic

/**
 * 多服务器枢纽（P1-8）：持有全部已保存账号与各自的 EmbyApi 连接。
 * 两种模式用户可选：
 * - 聚合模式（aggregate=true）：首页/搜索/媒体库跨勾选参与聚合的
 *   服务器汇总（可只选其中两三个，未勾选的不出现），
 *   条目带来源标识，点播按条目 serverKey 走对应服务器登录态；
 * - 单服务器模式：只看当前切换到的服务器，体验与旧版一致。
 * 只有一个服务器时两种模式表现相同、不显示来源标识。
 */
class ServerHub(
    val accounts: List<SavedServer>,
    val currentKey: String?,
    val aggregate: Boolean,
) {
    private val apis: Map<String, EmbyApi> =
        accounts.associate { it.key to EmbyApi(it.session) }

    val current: SavedServer? =
        ServerAccountsLogic.pickCurrent(accounts, currentKey)

    /**
     * 当前模式下参与展示的账号：聚合=勾选参与聚合的子集，
     * 单服务器=仅当前。勾选子集为空（删号后可能出现）时回退当前一台，
     * 不让聚合模式一片空白。
     */
    val visibleAccounts: List<SavedServer>
        get() = if (aggregate) {
            ServerAccountsLogic.aggregateAccounts(accounts)
                .ifEmpty { listOfNotNull(current) }
        } else listOfNotNull(current)

    /** 是否真的在聚合多台（决定要不要显示来源标识/分组标题）。 */
    val isAggregating: Boolean
        get() = aggregate && visibleAccounts.size > 1

    /** 按条目来源找连接；来源未知/已删时回退当前服务器。 */
    fun apiFor(serverKey: String): EmbyApi =
        apis[serverKey] ?: apis[current?.key] ?: EmbyApi(null)

    fun apiFor(item: MediaItem): EmbyApi = apiFor(item.serverKey)
    fun apiFor(person: Person): EmbyApi = apiFor(person.serverKey)
    fun apiFor(library: LibraryView): EmbyApi = apiFor(library.serverKey)

    fun currentApi(): EmbyApi = apiFor(current?.key ?: "")

    /** 来源标识（聚合多台时才有）：备注名/服务器名。 */
    fun sourceLabel(serverKey: String): String? =
        if (isAggregating)
            AggregateLogic.sourceLabel(serverKey, visibleAccounts)
        else null

    fun sourceLabel(item: MediaItem): String? = sourceLabel(item.serverKey)
    fun sourceLabel(person: Person): String? = sourceLabel(person.serverKey)
}
