package com.naturalist.authority.eol.hierarchy;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.Collection;
import java.util.List;

/** MyBatis mapper for {@code eol_hierarchy.release}. */
@Mapper
interface EolHierarchyReleaseMapper {

    String COLUMNS = " name, version, zenodo_record, archive_md5, imported_at, taxon_count, synonym_count ";

    @Select("SELECT" + COLUMNS + "FROM eol_hierarchy.release WHERE name = #{name}")
    EolHierarchyReleaseDbo selectByName(String name);

    @Select("<script>SELECT" + COLUMNS + "FROM eol_hierarchy.release"
            + " WHERE name IN <foreach item='n' collection='names' open='(' separator=',' close=')'>#{n}</foreach>"
            + " ORDER BY name</script>")
    List<EolHierarchyReleaseDbo> selectByNameSet(@Param("names") Collection<String> names);

    @Select("SELECT" + COLUMNS + "FROM eol_hierarchy.release ORDER BY name LIMIT #{limit} OFFSET #{offset}")
    List<EolHierarchyReleaseDbo> selectPage(@Param("limit") int limit, @Param("offset") int offset);

    @Select("""
            SELECT count(*) FROM (
                SELECT 1 FROM eol_hierarchy.release ORDER BY name OFFSET #{skip} LIMIT #{window}
            ) w
            """)
    int countInWindow(@Param("skip") int skip, @Param("window") int window);

    @Select("SELECT" + COLUMNS + "FROM eol_hierarchy.release ORDER BY imported_at DESC, name DESC LIMIT 1")
    EolHierarchyReleaseDbo selectCurrent();

    @Insert("""
            INSERT INTO eol_hierarchy.release (name, version, zenodo_record, archive_md5, imported_at, taxon_count,
                synonym_count)
            VALUES (#{name}, #{version}, #{zenodoRecord}, #{archiveMd5}, #{importedAt}, #{taxonCount}, #{synonymCount})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insert(EolHierarchyReleaseDbo dbo);

    @Update("""
            UPDATE eol_hierarchy.release SET
                version = #{version},
                zenodo_record = #{zenodoRecord},
                archive_md5 = #{archiveMd5},
                imported_at = #{importedAt},
                taxon_count = #{taxonCount},
                synonym_count = #{synonymCount}
            WHERE name = #{name}
            """)
    int updateByName(EolHierarchyReleaseDbo dbo);
}
