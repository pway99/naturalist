package com.naturalist.authority.eol.traits;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.Collection;
import java.util.List;

/** MyBatis mapper for {@code eol_traits.release}. */
@Mapper
interface EolTraitReleaseMapper {

    String COLUMNS = " name, snapshot, zenodo_record, archive_md5, licence, imported_at, trait_count, metadata_count,"
            + " inferred_count, resource_count ";

    @Select("SELECT" + COLUMNS + "FROM eol_traits.release WHERE name = #{name}")
    EolTraitReleaseDbo selectByName(String name);

    @Select("<script>SELECT" + COLUMNS + "FROM eol_traits.release"
            + " WHERE name IN <foreach item='n' collection='names' open='(' separator=',' close=')'>#{n}</foreach>"
            + " ORDER BY name</script>")
    List<EolTraitReleaseDbo> selectByNameSet(@Param("names") Collection<String> names);

    @Select("SELECT" + COLUMNS + "FROM eol_traits.release ORDER BY name LIMIT #{limit} OFFSET #{offset}")
    List<EolTraitReleaseDbo> selectPage(@Param("limit") int limit, @Param("offset") int offset);

    @Select("""
            SELECT count(*) FROM (
                SELECT 1 FROM eol_traits.release ORDER BY name OFFSET #{skip} LIMIT #{window}
            ) w
            """)
    int countInWindow(@Param("skip") int skip, @Param("window") int window);

    @Select("SELECT" + COLUMNS + "FROM eol_traits.release ORDER BY imported_at DESC, name DESC LIMIT 1")
    EolTraitReleaseDbo selectCurrent();

    @Insert("""
            INSERT INTO eol_traits.release (name, snapshot, zenodo_record, archive_md5, licence, imported_at,
                trait_count, metadata_count, inferred_count, resource_count)
            VALUES (#{name}, #{snapshot}, #{zenodoRecord}, #{archiveMd5}, CAST(#{licence} AS VARCHAR), #{importedAt},
                #{traitCount}, #{metadataCount}, #{inferredCount}, #{resourceCount})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insert(EolTraitReleaseDbo dbo);

    @Update("""
            UPDATE eol_traits.release SET
                snapshot = #{snapshot},
                zenodo_record = #{zenodoRecord},
                archive_md5 = #{archiveMd5},
                licence = CAST(#{licence} AS VARCHAR),
                imported_at = #{importedAt},
                trait_count = #{traitCount},
                metadata_count = #{metadataCount},
                inferred_count = #{inferredCount},
                resource_count = #{resourceCount}
            WHERE name = #{name}
            """)
    int updateByName(EolTraitReleaseDbo dbo);
}
