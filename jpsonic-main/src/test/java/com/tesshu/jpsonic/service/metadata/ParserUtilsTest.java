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
 * (C) 2022 tesshucom
 */

package com.tesshu.jpsonic.service.metadata;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.annotation.Documented;
import java.net.URISyntaxException;
import java.nio.file.Path;
import java.util.Optional;

import com.tesshu.jpsonic.infrastructure.filesystem.EmbeddedArtworkFormatPolicy;
import org.jaudiotagger.tag.images.Artwork;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class ParserUtilsTest {

    private Path createPath(String resourcePath) throws URISyntaxException {
        return Path.of(ParserUtilsTest.class.getResource(resourcePath).toURI());
    }

    @Documented
    private @interface GetArtworkDecision {
        @interface Conditions {
            @interface File {
                @interface IsDir {
                }

                @interface IsFile {
                }

                @interface IsNotApplicable {
                }

                @interface IsApplicable {
                }
            }

            @interface AudioFile {
                @interface NotReadable {
                }

                @interface Readable {
                }

                @interface Tag {
                    @interface Null {
                    }

                    @interface NotNull {

                        @interface IsWavAndNotExistingId3Tag {
                        }

                        @interface IsWavAndExistingId3Tag {
                        }

                        @interface IsNotWav {
                        }

                    }

                    @interface APIC {
                        @interface NotExist {
                        }

                        @interface Exist {
                        }

                        @interface Binary {
                            @interface NotExist {
                            }

                            @interface Exist {
                            }
                        }
                    }
                }
            }
        }

        @interface Results {
            @interface Empty {
            }

            @interface NotEmpty {
            }
        }
    }

    @Test
    void isEmbeddedArtworkApplicableTest() throws URISyntaxException {

        assertFalse(EmbeddedArtworkFormatPolicy
            .isEmbeddedArtworkApplicable(createPath("/MEDIAS/Metadata/tagger3/testdata")));

        // (Data formats for which no test resources currently exist are omitted)
        assertTrue(EmbeddedArtworkFormatPolicy
            .isEmbeddedArtworkApplicable(createPath("/MEDIAS/Metadata/tagger3/testdata/test.ogg")));
        // oga
        assertTrue(EmbeddedArtworkFormatPolicy
            .isEmbeddedArtworkApplicable(
                    createPath("/MEDIAS/Metadata/tagger3/testdata/test.flac")));
        assertTrue(EmbeddedArtworkFormatPolicy
            .isEmbeddedArtworkApplicable(createPath("/MEDIAS/Metadata/tagger3/testdata/01.mp3")));
        assertTrue(EmbeddedArtworkFormatPolicy
            .isEmbeddedArtworkApplicable(createPath("/MEDIAS/Metadata/tagger3/testdata/test.m4a")));
        // m4b
        assertTrue(EmbeddedArtworkFormatPolicy
            .isEmbeddedArtworkApplicable(
                    createPath("/MEDIAS/Metadata/tagger3/testdata/test123.wav")));
        assertTrue(EmbeddedArtworkFormatPolicy
            .isEmbeddedArtworkApplicable(
                    createPath("/MEDIAS/Metadata/tagger3/testdata/test1.wma")));
        assertTrue(EmbeddedArtworkFormatPolicy
            .isEmbeddedArtworkApplicable(
                    createPath("/MEDIAS/Metadata/tagger3/testdata/test138.aiff")));
        // aifc
        // aiff
        assertTrue(EmbeddedArtworkFormatPolicy
            .isEmbeddedArtworkApplicable(
                    createPath("/MEDIAS/Metadata/tagger3/testdata/test122.dsf")));

        assertFalse(EmbeddedArtworkFormatPolicy
            .isEmbeddedArtworkApplicable(createPath("/MEDIAS/Metadata/tagger3/dummy/empty.opus")));
    }

    @Nested
    class GetArtworkTest {

        @GetArtworkDecision.Conditions.File.IsDir
        @GetArtworkDecision.Results.Empty
        @Test
        void c01() throws URISyntaxException {
            Optional<Artwork> artwork = ParserUtils
                .getEmbeddedArtwork(createPath("/MEDIAS/Metadata/tagger3/testdata"));
            assertTrue(artwork.isEmpty());
        }

        @GetArtworkDecision.Conditions.File.IsFile
        @GetArtworkDecision.Conditions.File.IsNotApplicable
        @GetArtworkDecision.Results.Empty
        @Test
        void c02() throws URISyntaxException {
            Optional<Artwork> artwork = ParserUtils
                .getEmbeddedArtwork(createPath("/MEDIAS/Metadata/tagger3/testdata/test.stem.mp4"));
            assertTrue(artwork.isEmpty());
        }

        @GetArtworkDecision.Conditions.File.IsFile
        @GetArtworkDecision.Conditions.File.IsApplicable
        @GetArtworkDecision.Conditions.AudioFile.NotReadable
        @GetArtworkDecision.Results.Empty
        @Test
        void c03() throws URISyntaxException {
            Optional<Artwork> artwork = ParserUtils
                .getEmbeddedArtwork(createPath("/MEDIAS/Metadata/tagger3/testdata/testV25.wav"));
            assertTrue(artwork.isEmpty());
        }

        @GetArtworkDecision.Conditions.File.IsFile
        @GetArtworkDecision.Conditions.File.IsApplicable
        @GetArtworkDecision.Conditions.AudioFile.Readable
        @GetArtworkDecision.Conditions.AudioFile.Tag.Null
        @GetArtworkDecision.Results.Empty
        @Test
        void c04() throws URISyntaxException {
            Optional<Artwork> artwork = ParserUtils
                .getEmbeddedArtwork(createPath("/MEDIAS/Metadata/tagger3/testdata/01.mp3"));
            assertTrue(artwork.isEmpty());
        }

        @GetArtworkDecision.Conditions.File.IsFile
        @GetArtworkDecision.Conditions.File.IsApplicable
        @GetArtworkDecision.Conditions.AudioFile.Readable
        @GetArtworkDecision.Conditions.AudioFile.Tag.NotNull.IsWavAndNotExistingId3Tag
        @GetArtworkDecision.Results.Empty
        @Test
        void c05() throws URISyntaxException {
            Optional<Artwork> artwork = ParserUtils
                .getEmbeddedArtwork(createPath("/MEDIAS/Metadata/tagger3/tagged/mc4pc.wav"));
            assertTrue(artwork.isEmpty());
        }

        @GetArtworkDecision.Conditions.File.IsFile
        @GetArtworkDecision.Conditions.File.IsApplicable
        @GetArtworkDecision.Conditions.AudioFile.Readable
        @GetArtworkDecision.Conditions.AudioFile.Tag.NotNull.IsWavAndExistingId3Tag
        @GetArtworkDecision.Conditions.AudioFile.Tag.APIC.NotExist
        @GetArtworkDecision.Results.Empty
        @Test
        void c06() throws URISyntaxException {
            Optional<Artwork> artwork = ParserUtils
                .getEmbeddedArtwork(createPath("/MEDIAS/Metadata/tagger3/tagged/test.wav"));
            assertTrue(artwork.isEmpty());
        }

        @GetArtworkDecision.Conditions.File.IsFile
        @GetArtworkDecision.Conditions.File.IsApplicable
        @GetArtworkDecision.Conditions.AudioFile.Readable
        @GetArtworkDecision.Conditions.AudioFile.Tag.NotNull.IsWavAndExistingId3Tag
        @GetArtworkDecision.Conditions.AudioFile.Tag.APIC.Exist
        @GetArtworkDecision.Conditions.AudioFile.Tag.APIC.Binary.Exist
        @GetArtworkDecision.Results.NotEmpty
        @Test
        void c07() throws URISyntaxException {
            Optional<Artwork> artwork = ParserUtils
                .getEmbeddedArtwork(
                        createPath("/MEDIAS/Metadata/tagger3/tagged/test-with-coverart.wav"));
            assertFalse(artwork.isEmpty());
        }

        @GetArtworkDecision.Conditions.File.IsFile
        @GetArtworkDecision.Conditions.File.IsApplicable
        @GetArtworkDecision.Conditions.AudioFile.Readable
        @GetArtworkDecision.Conditions.AudioFile.Tag.NotNull.IsNotWav
        @GetArtworkDecision.Conditions.AudioFile.Tag.APIC.NotExist
        @GetArtworkDecision.Results.Empty
        @Test
        void c08() throws URISyntaxException {
            Optional<Artwork> artwork = ParserUtils
                .getEmbeddedArtwork(createPath("/MEDIAS/Metadata/tagger3/tagged/01.mp3"));
            assertTrue(artwork.isEmpty());
        }

        @GetArtworkDecision.Conditions.File.IsFile
        @GetArtworkDecision.Conditions.File.IsApplicable
        @GetArtworkDecision.Conditions.AudioFile.Readable
        @GetArtworkDecision.Conditions.AudioFile.Tag.NotNull.IsNotWav
        @GetArtworkDecision.Conditions.AudioFile.Tag.APIC.Exist
        @GetArtworkDecision.Conditions.AudioFile.Tag.APIC.Binary.NotExist
        @GetArtworkDecision.Results.Empty
        @Test
        void c09() throws URISyntaxException {
            Optional<Artwork> artwork = ParserUtils
                .getEmbeddedArtwork(createPath("/MEDIAS/Metadata/tagger3/tagged/test_rm_img.flac"));
            assertTrue(artwork.isEmpty());
        }

        @GetArtworkDecision.Conditions.File.IsFile
        @GetArtworkDecision.Conditions.File.IsApplicable
        @GetArtworkDecision.Conditions.AudioFile.Readable
        @GetArtworkDecision.Conditions.AudioFile.Tag.NotNull.IsNotWav
        @GetArtworkDecision.Conditions.AudioFile.Tag.APIC.Exist
        @GetArtworkDecision.Conditions.AudioFile.Tag.APIC.Binary.Exist
        @GetArtworkDecision.Results.NotEmpty
        @Test
        void c10() throws URISyntaxException {
            Optional<Artwork> artwork = ParserUtils
                .getEmbeddedArtwork(createPath("/MEDIAS/Metadata/tagger3/tagged/test.flac"));
            assertFalse(artwork.isEmpty());
        }
    }

    @Test
    void testParseDoubleToInt() {
        assertEquals(12, ParserUtils.parseDoubleToInt("12"));
        assertEquals(12, ParserUtils.parseDoubleToInt("12.34"));
        assertNull(ParserUtils.parseDoubleToInt("12L"));
    }
}
