package org.wikipedia.gallery

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.wikipedia.Constants
import org.wikipedia.commons.ImageTagsProvider
import org.wikipedia.dataclient.ServiceFactory
import org.wikipedia.dataclient.WikiSite
import org.wikipedia.dataclient.wikidata.Entities
import org.wikipedia.page.PageTitle
import org.wikipedia.util.Resource

class GalleryViewModel(savedStateHandle: SavedStateHandle) : ViewModel() {
    val pageTitle = savedStateHandle.get<PageTitle>(Constants.ARG_TITLE)
    val wikiSite = savedStateHandle.get<WikiSite>(Constants.ARG_WIKISITE)!!
    val revision = savedStateHandle[GalleryActivity.EXTRA_REVISION] as Long?
    var initialFilename = savedStateHandle.get<String>(GalleryActivity.EXTRA_FILENAME)

    /** Where to pick up a video that another screen was playing and handed over to the gallery. */
    val handedOverVideoPositionMillis = savedStateHandle.get<Long>(GalleryActivity.EXTRA_VIDEO_POSITION)
    private var hasResumedHandedOverVideo = false

    private val _uiState = MutableStateFlow(Resource<MediaList>())
    val uiState = _uiState.asStateFlow()

    private val _descriptionState = MutableStateFlow(Resource<Pair<Boolean, Entities.Entity?>>())
    val descriptionState = _descriptionState.asStateFlow()

    /**
     * Gives the position at which to resume a handed-over video the first time it's asked for, and
     * null after that, so that the video doesn't jump back there when its view is recreated.
     */
    fun takeHandedOverVideoPosition(): Long? {
        if (hasResumedHandedOverVideo) {
            return null
        }
        hasResumedHandedOverVideo = true
        return handedOverVideoPositionMillis
    }

    fun fetchGalleryItems() {
        if (pageTitle == null) {
            // A file shown on its own, outside of any article, such as a video from the feed. Its
            // type must be right, since only video items get a list of transcodes to play from,
            // and the original file is what Wikimedia rate-limits.
            val item = initialFilename?.let {
                MediaListItem(title = it, type = if (handedOverVideoPositionMillis != null) "video" else "image", showInGallery = true)
            }
            _uiState.value = Resource.Success(MediaList(listOfNotNull(item)))
            return
        }
        _uiState.value = Resource.Loading()
        viewModelScope.launch(CoroutineExceptionHandler { _, throwable ->
            _uiState.value = Resource.Error(throwable)
        }) {
            pageTitle?.let {
                val response = if (revision != null) ServiceFactory.getRest(it.wikiSite).getMediaList(it.prefixedText, revision) else ServiceFactory.getRest(it.wikiSite).getMediaList(it.prefixedText)
                _uiState.value = Resource.Success(response)
            }
        }
    }

    fun fetchGalleryDescription(pageTitle: PageTitle) {
        _descriptionState.value = Resource.Loading()
        viewModelScope.launch(CoroutineExceptionHandler { _, throwable ->
            _descriptionState.value = Resource.Error(throwable)
        }) {
            val firstEntity = async { ServiceFactory.get(Constants.commonsWikiSite).getEntitiesByTitleSuspend(pageTitle.prefixedText, Constants.COMMONS_DB_NAME).first }
            val protectionInfoResponse = async { ServiceFactory.get(Constants.commonsWikiSite).getProtectionWithUserInfo(pageTitle.prefixedText) }
            val isProtected = protectionInfoResponse.await().query?.isEditProtected == true
            _descriptionState.value = Resource.Success(isProtected to firstEntity.await())
        }
    }

    fun getCaptions(entity: Entities.Entity?): Map<String, String> {
        return entity?.getLabels()?.values?.associate { it.language to it.value }.orEmpty()
    }

    fun getDepicts(entity: Entities.Entity?): List<String> {
        return ImageTagsProvider.getDepictsClaims(entity?.getStatements().orEmpty())
    }
}
