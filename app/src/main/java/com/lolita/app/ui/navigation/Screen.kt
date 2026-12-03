package com.lolita.app.ui.navigation

sealed interface Screen {
    val route: String

    data object Square : Screen { override val route = "square" }
    data object Wishlist : Screen { override val route = "wishlist" }

    data object ItemList : Screen {
        override val route = "item_list"
    }

    data object ItemSourceSupplement : Screen {
        override val route = "item_source_supplement/{itemId}"
        fun createRoute(itemId: Long) = "item_source_supplement/$itemId"
    }

    data object ItemDetail : Screen {
        override val route = "item_detail/{itemId}"
        fun createRoute(itemId: Long) = "item_detail/$itemId"
    }

    data object Mannequin : Screen {
        override val route = "mannequin/{itemId}"
        fun createRoute(itemId: Long) = "mannequin/$itemId"
    }

    data object MannequinRetry : Screen {
        override val route = "mannequin_retry/{itemId}/{retryTaskId}"
        fun createRoute(itemId: Long, taskId: String) = "mannequin_retry/$itemId/${android.net.Uri.encode(taskId)}"
    }

    data object ItemEdit : Screen {
        override val route = "item_edit/{itemId}?defaultStatus={defaultStatus}&parentId={parentId}&draftId={draftId}&defaultLocationId={defaultLocationId}&defaultStorageNodeId={defaultStorageNodeId}&defaultFamily={defaultFamily}"
        fun createRoute(
            itemId: Long? = null,
            defaultStatus: String? = null,
            parentId: Long? = null,
            draftId: String? = null,
            defaultLocationId: Long? = null,
            defaultStorageNodeId: Long? = null,
            defaultFamily: com.lolita.app.domain.model.WardrobeFamily? = null
        ): String {
            val id = itemId ?: 0L
            val queryParams = buildList {
                if (defaultStatus != null) add("defaultStatus=$defaultStatus")
                if (parentId != null) add("parentId=$parentId")
                if (draftId != null) add("draftId=${android.net.Uri.encode(draftId)}")
                if (defaultLocationId != null) add("defaultLocationId=$defaultLocationId")
                if (defaultStorageNodeId != null) add("defaultStorageNodeId=$defaultStorageNodeId")
                if (defaultFamily != null) add("defaultFamily=${defaultFamily.name}")
            }.joinToString("&")
            return if (queryParams.isNotEmpty()) "item_edit/$id?$queryParams" else "item_edit/$id"
        }
    }

    data object ReferencePrice : Screen {
        override val route = "reference_price/{itemId}"
        fun createRoute(itemId: Long) = "reference_price/$itemId"
    }
    data object AfterSale : Screen {
        override val route = "after_sale/{priceId}"
        fun createRoute(priceId: Long) = "after_sale/$priceId"
    }
    data object RefundEdit : Screen {
        override val route = "refund_edit/{priceId}"
        fun createRoute(priceId: Long) = "refund_edit/$priceId"
    }
    data object CancelOrder : Screen {
        override val route = "cancel_order/{priceId}"
        fun createRoute(priceId: Long) = "cancel_order/$priceId"
    }

    data object PriceManage : Screen {
        override val route = "price_manage/{itemId}"
        fun createRoute(itemId: Long) = "price_manage/$itemId"
    }

    data object PriceEdit : Screen {
        override val route = "price_edit/{itemId}/{priceId}"
        fun createRoute(itemId: Long, priceId: Long? = null) = if (priceId != null) "price_edit/$itemId/$priceId" else "price_edit/$itemId/0"
    }

    data object PaymentManage : Screen {
        override val route = "payment_manage/{priceId}"
        fun createRoute(priceId: Long) = "payment_manage/$priceId"
    }

    data object PaymentEdit : Screen {
        override val route = "payment_edit/{priceId}/{paymentId}?stageId={stageId}"
        fun createRoute(priceId: Long, paymentId: Long? = null, stageId: Long? = null) = "payment_edit/$priceId/${paymentId ?: 0}?stageId=${stageId ?: 0}"
    }

    data object CoordinateDetail : Screen {
        override val route = "coordinate_detail/{coordinateId}"
        fun createRoute(coordinateId: Long) = "coordinate_detail/$coordinateId"
    }

    data object CoordinateEdit : Screen {
        override val route = "coordinate_edit/{coordinateId}"
        fun createRoute(coordinateId: Long? = null) = if (coordinateId != null) "coordinate_edit/$coordinateId" else "coordinate_edit/0"
    }

    data object OutfitLogList : Screen {
        override val route = "outfit_log_list"
    }

    data object OutfitLogDetail : Screen {
        override val route = "outfit_log_detail/{logId}"
        fun createRoute(logId: Long) = "outfit_log_detail/$logId"
    }

    data object OutfitLogEdit : Screen {
        override val route = "outfit_log_edit/{logId}"
        fun createRoute(logId: Long?) = if (logId != null) "outfit_log_edit/$logId" else "outfit_log_edit/0"
    }

    data object Stats : Screen {
        override val route = "stats"
    }

    data object Settings : Screen {
        override val route = "settings"
    }

    data object DisplaySettings : Screen { override val route = "display_settings" }

    data object Laboratory : Screen { override val route = "laboratory" }

    data object AiConfiguration : Screen { override val route = "ai_configuration" }

    data object BrandManage : Screen {
        override val route = "brand_manage"
    }

    data object CategoryManage : Screen {
        override val route = "category_manage"
    }

    data object BackupRestore : Screen {
        override val route = "backup_restore"
    }


    data object StyleManage : Screen {
        override val route = "style_manage"
    }

    data object SeasonManage : Screen {
        override val route = "season_manage"
    }

    data object TaobaoImport : Screen {
        override val route = "taobao_import"
    }

    data object TaobaoProductImport : Screen {
        override val route = "taobao_product_import"
    }

    data object TaobaoImportGuide : Screen {
        override val route = "taobao_import_guide"
    }

    data object Recommendation : Screen {
        override val route = "recommendation/{itemId}"
        fun createRoute(itemId: Long) = "recommendation/$itemId"
    }

    data object TryOnMaterial : Screen {
        override val route = "try_on_material/{itemId}?taskId={taskId}"
        fun createRoute(itemId: Long, taskId: String? = null) = "try_on_material/$itemId?taskId=${android.net.Uri.encode(taskId.orEmpty())}"
    }
    data object AddAccessory : Screen {
        override val route = "add_accessory/{itemId}?baseResultId={baseResultId}&taskId={taskId}"
        fun createRoute(itemId: Long, baseResultId: Long? = null, taskId: String? = null) = "add_accessory/$itemId?baseResultId=${baseResultId ?: 0L}&taskId=${android.net.Uri.encode(taskId.orEmpty())}"
    }

    data object TryOn : Screen {
        override val route = "virtual_try_on?itemId={itemId}&coordinateId={coordinateId}&useMaterial={useMaterial}"
        fun createRoute(itemId: Long? = null, coordinateId: Long? = null, useMaterial: Boolean = false): String =
            "virtual_try_on?itemId=${itemId ?: 0L}&coordinateId=${coordinateId ?: 0L}" + if (useMaterial) "&useMaterial=true" else ""
    }

    data object TryOnRetry : Screen {
        override val route = "virtual_try_on_retry/{retryTaskId}"
        fun createRoute(taskId: String) = "virtual_try_on_retry/${android.net.Uri.encode(taskId)}"
    }

    data object PersonalModels : Screen { override val route = "personal_models" }

    data object PersonalModelEdit : Screen {
        override val route = "personal_model_edit?modelId={modelId}&retryTaskId={retryTaskId}"
        fun createRoute(modelId: Long? = null, retryTaskId: String? = null): String =
            "personal_model_edit?modelId=${modelId ?: 0L}&retryTaskId=${android.net.Uri.encode(retryTaskId.orEmpty())}"
    }

    data object ImageTasks : Screen { override val route = "image_tasks" }

    data object MaterialBatch : Screen {
        override val route = "material_batch?batchId={batchId}&itemId={itemId}&phase={phase}"
        fun createRoute(batchId:String?=null,itemId:Long?=null,phase:String?=null) =
            "material_batch?batchId=${android.net.Uri.encode(batchId.orEmpty())}&itemId=${itemId ?: 0L}&phase=${android.net.Uri.encode(phase.orEmpty())}"
    }

    data object ImageTaskDetail : Screen {
        override val route = "image_task/{taskId}"
        fun createRoute(id: String) = "image_task/${android.net.Uri.encode(id)}"
    }

    data object QuickOutfitLog : Screen {
        override val route = "quick_outfit_log"
    }

    data object ThemeSelect : Screen {
        override val route = "theme_select"
    }

    data object FilteredItemList : Screen {
        override val route = "filtered_item_list?filterType={filterType}&filterValue={filterValue}&title={title}"
        fun createRoute(filterType: String, filterValue: String, title: String): String {
            return "filtered_item_list?filterType=${android.net.Uri.encode(filterType)}&filterValue=${android.net.Uri.encode(filterValue)}&title=${android.net.Uri.encode(title)}"
        }
    }

    data object LocationManage : Screen {
        override val route = "location_manage"
    }

    data object SourceManage : Screen {
        override val route = "source_manage"
    }

    data object AttributeManage : Screen {
        override val route = "attribute_manage"
    }

    data object LocationDetail : Screen {
        override val route = "location_detail/{locationId}?nodeId={nodeId}"
        fun createRoute(locationId: Long, nodeId: Long? = null): String =
            "location_detail/$locationId" + (nodeId?.let { "?nodeId=$it" } ?: "")
    }

}
