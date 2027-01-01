/*
 * This file is part of Jpsonic.
 *
 * Jpsonic is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * Jpsonic is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General License for more details.
 *
 * You should have received a copy of the GNU General License
 * along with this program. If not, see <http://www.gnu.org/licenses/>.
 *
 * (C) 2018 tesshucom
 */

package com.tesshu.jpsonic.infrastructure.scanner;

import java.io.IOException;

import com.tesshu.jpsonic.domain.model.MediaFile;
import com.tesshu.jpsonic.infrastructure.settings.SettingsFacade;
import com.tesshu.jpsonic.persistence.param.ShuffleSelectionParam;
import jakarta.annotation.Nonnull;
import org.apache.lucene.index.Term;
import org.apache.lucene.search.BooleanClause;
import org.apache.lucene.search.BooleanQuery;
import org.apache.lucene.search.Query;
import org.apache.lucene.search.TermQuery;
import org.springframework.stereotype.Component;

/**
 * Factory class for constructing Lucene queries for music search. This class
 * delegates Lucene-specific query construction to {@link LuceneQueryBuilder},
 * and manages application-specific concerns like index scheme and composer
 * field inclusion.
 */
@Component
class LegacyQueryFactory {

    private final LuceneQueryBuilder luceneQueryBuilder;
    private final QueryFactory queryFactory;

    private static final String MEDIA_TYPE = SearchIndexFields.mediaType.value();

    /**
     * Constructs a QueryFactory.
     *
     * @param settingsFacade  the settings
     * @param analyzerFactory the analyzer factory
     */
    LegacyQueryFactory(SettingsFacade settingsFacade, AnalyzerFactory analyzerFactory,
            QueryFactory queryFactory) {
        this.queryFactory = queryFactory;
        this.luceneQueryBuilder = new LuceneQueryBuilder(analyzerFactory, settingsFacade);
    }

    Query getRandomSongs(@Nonnull ShuffleSelectionParam criteria) throws IOException {
        BooleanQuery.Builder query = new BooleanQuery.Builder();

        query
            .add(new TermQuery(new Term(MEDIA_TYPE, MediaFile.Type.MUSIC.name())),
                    BooleanClause.Occur.MUST);

        if (criteria.getGenres() != null && !criteria.getGenres().isEmpty()) {
            query
                .add(luceneQueryBuilder.buildGenreQuery(criteria.getGenres()),
                        BooleanClause.Occur.MUST);
        }

        if (criteria.getFromYear() != null || criteria.getToYear() != null) {
            query
                .add(queryFactory
                    .createYearRangeQuery(criteria.getFromYear(), criteria.getToYear()),
                        BooleanClause.Occur.MUST);
        }
        query
            .add(queryFactory.createFolderQuery(false, criteria.getMusicFolders()),
                    BooleanClause.Occur.MUST);
        return query.build();
    }
}
