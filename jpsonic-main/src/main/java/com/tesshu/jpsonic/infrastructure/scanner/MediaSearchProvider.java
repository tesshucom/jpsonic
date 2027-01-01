/*
 * This file is part of Jpsonic.
 *
 * Jpsonic is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * Jpsonic is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <http://www.gnu.org/licenses/>.
 *
 * (C) 2009 Sindre Mehus
 * (C) 2016 Airsonic Authors
 * (C) 2018 tesshucom
 */

package com.tesshu.jpsonic.infrastructure.scanner;

import static org.springframework.util.ObjectUtils.isEmpty;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.stream.Collectors;

import com.tesshu.jpsonic.domain.model.MusicFolder;
import com.tesshu.jpsonic.domain.provider.master.GenreMasterProvider;
import com.tesshu.jpsonic.infrastructure.core.RandomNumberGenerator;
import com.tesshu.jpsonic.infrastructure.search.LegacyIndexedRandomizer;
import com.tesshu.jpsonic.infrastructure.search.LegacySearch;
import com.tesshu.jpsonic.infrastructure.search.LegacySearchResult;
import com.tesshu.jpsonic.infrastructure.search.criteria.HttpSearchCriteria;
import com.tesshu.jpsonic.infrastructure.settings.SKeys;
import com.tesshu.jpsonic.infrastructure.settings.SettingsFacade;
import com.tesshu.jpsonic.persistence.api.entity.Album;
import com.tesshu.jpsonic.persistence.api.entity.MediaFile;
import com.tesshu.jpsonic.persistence.api.entity.MediaFile.MediaType;
import com.tesshu.jpsonic.persistence.api.repository.AlbumDao;
import com.tesshu.jpsonic.persistence.api.repository.MediaFileDao;
import com.tesshu.jpsonic.persistence.param.ShuffleSelectionParam;
import org.apache.lucene.document.Document;
import org.apache.lucene.search.IndexSearcher;
import org.apache.lucene.search.Query;
import org.apache.lucene.search.TopDocs;
import org.checkerframework.checker.nullness.qual.NonNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Implementation of the SearchService interface providing various search
 * capabilities over music data indexed with Lucene.
 * 
 * <p>
 * This service handles executing Lucene queries, converting search results into
 * domain entities, caching random search results, and managing pagination and
 * filtering based on music folders, genres, artists, and media types.
 * </p>
 * 
 * <p>
 * Dependencies include:
 * <ul>
 * <li>Lucene utilities for search execution and query building</li>
 * <li>Data access objects (DAOs) for Albums and MediaFiles</li>
 * <li>Application-specific utilities and settings services</li>
 * </ul>
 * </p>
 * 
 * <p>
 * The service supports both standard web search criteria and UPnP search
 * criteria, offering random selection capabilities with caching to optimize
 * performance.
 * </p>
 * 
 * <p>
 * Exception handling ensures that IO and Lucene-related errors are logged
 * without crashing the service, and resources such as IndexSearcher are
 * properly released.
 * </p>
 * 
 * @see SearchService
 * @see QueryFactory
 * @see IndexManager
 */
@Service
public class MediaSearchProvider implements LegacySearch, LegacyIndexedRandomizer {

    private static final Logger LOG = LoggerFactory.getLogger(MediaSearchProvider.class);

    private final LegacyQueryFactory legacyQueryFactory;
    private final QueryFactory queryFactory;
    private final SearcherAccessor searcherAccessor;
    private final SearchServiceUtilities util;
    private final SettingsFacade settingsFacade;
    private final MediaFileDao mediaFileDao;
    private final AlbumDao albumDao;
    private final GenreMasterProvider genreMasterProvider;
    private final RandomNumberGenerator randomGenerator;

    MediaSearchProvider(LegacyQueryFactory legacyQueryFactory, QueryFactory queryFactory,
            SearcherAccessor searcherAccessor, SearchServiceUtilities util,
            SettingsFacade settingsFacade, MediaFileDao mediaFileDao, AlbumDao albumDao,
            GenreMasterProvider genreMasterProvider, RandomNumberGenerator randomGenerator) {
        super();
        this.legacyQueryFactory = legacyQueryFactory;
        this.queryFactory = queryFactory;
        this.searcherAccessor = searcherAccessor;
        this.util = util;
        this.settingsFacade = settingsFacade;
        this.mediaFileDao = mediaFileDao;
        this.albumDao = albumDao;
        this.genreMasterProvider = genreMasterProvider;
        this.randomGenerator = randomGenerator;
    }

    // Logs the search query if settings and log level allow it
    private void logSearchQueryIfNeeded(HttpSearchCriteria criteria) {
        if (settingsFacade.get(SKeys.general.search.outputSearchQuery) && LOG.isInfoEnabled()) {
            LOG
                .info("Web: Multi-field search : {} -> query:{}, offset:{}, count:{}",
                        criteria.targetType(), criteria.input(), criteria.offset(),
                        criteria.count());
        }
    }

    int id(@NonNull Document document) {
        return Integer.parseInt(document.get(SearchIndexFields.id.value()));
    }

    int round(long value) {
        return (int) value;
    }

    @Override
    public LegacySearchResult search(HttpSearchCriteria criteria) {
        LegacySearchResult result = new LegacySearchResult();
        int offset = criteria.offset();
        int count = criteria.count();
        result.setOffset(offset);

        // Return early if count is less than or equal to zero
        if (count <= 0) {
            return result;
        }

        // Get the IndexSearcher for the given target type
        IndexSearcher searcher = searcherAccessor.getSearcher(criteria.targetType());
        if (searcher == null) {
            return result;
        }

        try {
            // Execute search with offset + count to allow paging
            TopDocs topDocs = searcher.search(criteria.parsedQuery(), offset + count);

            // Get the rounded total number of hits
            int totalHits = util.round(topDocs.totalHits.value());
            result.setTotalHits(totalHits);

            // Calculate the result range (start to end) safely within bounds
            int start = Math.min(offset, totalHits);
            int end = Math.min(start + count, totalHits);

            // Add documents in the specified range to the result if they match
            for (int i = start; i < end; i++) {
                util
                    .addIfAnyMatch(result, criteria.targetType(),
                            searcher.storedFields().document(topDocs.scoreDocs[i].doc));
            }

            // Log the search query info if logging is enabled
            logSearchQueryIfNeeded(criteria);

        } catch (IOException e) {
            // Handle search failure
            LOG.error("Failed to execute Lucene search.", e);
        } finally {
            // Always release the searcher to avoid resource leaks
            searcherAccessor.release(criteria.targetType(), searcher);
        }

        return result;
    }

    /**
     * Common processing of random method.
     *
     * @param count            Number of albums to return.
     * @param idToListCallback Callback to get D from id and store it in List
     */
    private <D> List<D> createRandomDocsList(long count, IndexSearcher searcher, Query query,
            BiConsumer<List<D>, Integer> idToListCallback) throws IOException {

        // Get all matching document IDs from Lucene
        List<Integer> docIds = Arrays
            .stream(searcher.search(query, Integer.MAX_VALUE).scoreDocs)
            .map(sd -> sd.doc)
            .collect(Collectors.toList());

        List<D> result = new ArrayList<>();

        // Randomly pick documents until the desired count is reached or list is
        // exhausted
        while (!docIds.isEmpty() && result.size() < count) {
            int randomIndex = randomGenerator.nextInt(docIds.size());

            // Fetch the document at the random position
            Document document = searcher.storedFields().document(docIds.get(randomIndex));

            // Convert the document ID and add to result via the callback
            idToListCallback.accept(result, id(document));

            // Remove selected doc to avoid duplicates
            docIds.remove(randomIndex);
        }

        return result;
    }

    @SuppressWarnings("PMD.LambdaCanBeMethodReference") // false positive
    @Override
    public List<MediaFile> getRandomSongs(ShuffleSelectionParam criteria) {
        IndexSearcher searcher = searcherAccessor.getSearcher(IndexType.SONG);

        // Return empty list if no searcher is available (e.g., on first startup)
        if (searcher == null) {
            return Collections.emptyList();
        }

        try {
            // Build query to fetch candidate songs for random selection
            Query query = legacyQueryFactory.getRandomSongs(criteria);

            // Create a random list of MediaFile objects using the callback
            return createRandomDocsList(criteria.getCount(), searcher, query,
                    (resultList, id) -> util.addMediaFileIfAnyMatch(resultList, id));

        } catch (IOException e) {
            // Log any Lucene or IO-related failures
            LOG.error("Failed to search for random songs.", e);
        } finally {
            // Always release the searcher to prevent resource leaks
            searcherAccessor.release(IndexType.SONG, searcher);
        }

        // Return empty list if something went wrong
        return Collections.emptyList();
    }

    @SuppressWarnings("PMD.LambdaCanBeMethodReference") // false positive
    @Override
    public List<MediaFile> getRandomAlbums(int count, List<MusicFolder> musicFolders) {
        // Get Lucene IndexSearcher for albums
        IndexSearcher searcher = searcherAccessor.getSearcher(IndexType.ALBUM);

        // Return empty list if searcher is unavailable (e.g., index not ready)
        if (searcher == null) {
            return Collections.emptyList();
        }

        try {
            // Create query to retrieve albums from the given folders
            Query query = queryFactory.getRandomAlbums(musicFolders);

            // Select random documents and convert them to MediaFile objects
            return createRandomDocsList(count, searcher, query,
                    (resultList, id) -> util.addMediaFileIfAnyMatch(resultList, id));

        } catch (IOException e) {
            // Log error if Lucene search fails
            LOG.error("Failed to search for random albums.", e);

        } finally {
            // Ensure resources are properly released
            searcherAccessor.release(IndexType.ALBUM, searcher);
        }

        // Fallback: return empty list if exception occurs
        return Collections.emptyList();
    }

    @Override
    public List<MediaFile> getAlbumsByGenres(String genres, long offset, long count,
            List<MusicFolder> musicFolders) {
        if (isEmpty(genres)) {
            return Collections.emptyList();
        }
        List<String> preAnalyzedGenres = genreMasterProvider
            .findPreAnalyzedGenres(Arrays.asList(genres), true);
        return mediaFileDao.getAlbumsByGenre(offset, count, preAnalyzedGenres, musicFolders);
    }

    @Override
    public List<Album> getAlbumId3sByGenres(String genres, long offset, long count,
            List<MusicFolder> musicFolders) {
        if (isEmpty(genres)) {
            return Collections.emptyList();
        }
        List<String> preAnalyzedGenres = genreMasterProvider
            .findPreAnalyzedGenres(Arrays.asList(genres), false);
        return albumDao.getAlbumsByGenre(offset, count, preAnalyzedGenres, musicFolders);
    }

    @Override
    public List<MediaFile> getSongsByGenres(String genres, long offset, long count,
            List<MusicFolder> musicFolders, MediaFile.MediaType... types) {
        // Return empty list if genres string is null or empty
        if (isEmpty(genres)) {
            return Collections.emptyList();
        }

        // Convert input genres string (already processed as a list) into pre-analyzed
        // genre tokens
        List<String> preAnalyzedGenres = genreMasterProvider
            .findPreAnalyzedGenres(Arrays.asList(genres), true);

        // Use provided media types or default to MUSIC and AUDIOBOOK
        List<MediaType> targetTypes = (types.length == 0)
                ? Arrays.asList(MediaType.MUSIC, MediaType.AUDIOBOOK)
                : Arrays.asList(types);
        // Delegate search to DAO
        return mediaFileDao
            .getSongsByGenre(preAnalyzedGenres, offset, count, musicFolders, targetTypes);
    }

    @Override
    @SuppressWarnings("PMD.LambdaCanBeMethodReference") // false positive
    public List<Album> getRandomAlbumsId3(int count, List<MusicFolder> musicFolders) {
        // Obtain IndexSearcher for ID3-based albums
        IndexSearcher searcher = searcherAccessor.getSearcher(IndexType.ALBUM_ID3);

        // Return empty list if index is not available
        if (searcher == null) {
            return Collections.emptyList();
        }

        try {
            // Build query to search for random albums (ID3-based) within the given folders
            Query query = queryFactory.getRandomAlbumsId3(musicFolders);

            // Fetch random album documents and convert them to Album entities
            return createRandomDocsList(count, searcher, query,
                    (resultList, id) -> util.addAlbumId3IfAnyMatch(resultList, id));
        } catch (IOException e) {
            // Log any IO or Lucene search error
            LOG.error("Failed to search for random albums (ID3).", e);

        } finally {
            // Ensure the IndexSearcher is always released
            searcherAccessor.release(IndexType.ALBUM_ID3, searcher);
        }

        // Fallback in case of errors
        return Collections.emptyList();
    }
}
