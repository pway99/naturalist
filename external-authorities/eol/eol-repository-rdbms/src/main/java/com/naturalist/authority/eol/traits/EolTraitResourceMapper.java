package com.naturalist.authority.eol.traits;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.Collection;
import java.util.List;

/** MyBatis mapper for {@code eol_traits.resource}. */
@Mapper
interface EolTraitResourceMapper {

    String COLUMNS = """
             id, slug, title, partner, partner_home, description, repository_id, zenodo_record, licence,
            licence_origin\s""";

    @Select("SELECT" + COLUMNS + "FROM eol_traits.resource WHERE slug = #{slug}")
    EolTraitResourceDbo selectBySlug(String slug);

    @Select("<script>SELECT" + COLUMNS + "FROM eol_traits.resource"
            + " WHERE slug IN <foreach item='s' collection='slugs' open='(' separator=',' close=')'>#{s}</foreach>"
            + " ORDER BY slug</script>")
    List<EolTraitResourceDbo> selectBySlugSet(@Param("slugs") Collection<String> slugs);

    @Select("SELECT" + COLUMNS + "FROM eol_traits.resource ORDER BY slug LIMIT #{limit} OFFSET #{offset}")
    List<EolTraitResourceDbo> selectPage(@Param("limit") int limit, @Param("offset") int offset);

    @Select("""
            SELECT count(*) FROM (
                SELECT 1 FROM eol_traits.resource ORDER BY slug OFFSET #{skip} LIMIT #{window}
            ) w
            """)
    int countInWindow(@Param("skip") int skip, @Param("window") int window);

    @Insert("""
            INSERT INTO eol_traits.resource (id, slug, title, partner, partner_home, description, repository_id,
                zenodo_record, licence, licence_origin)
            VALUES (#{id}, #{slug}, #{title}, CAST(#{partner} AS TEXT), CAST(#{partnerHome} AS TEXT),
                CAST(#{description} AS TEXT), CAST(#{repositoryId} AS INT), CAST(#{zenodoRecord} AS VARCHAR),
                #{licence}, #{licenceOrigin})
            """)
    int insert(EolTraitResourceDbo dbo);

    @Update("""
            UPDATE eol_traits.resource SET
                title = #{title},
                partner = CAST(#{partner} AS TEXT),
                partner_home = CAST(#{partnerHome} AS TEXT),
                description = CAST(#{description} AS TEXT),
                repository_id = CAST(#{repositoryId} AS INT),
                zenodo_record = CAST(#{zenodoRecord} AS VARCHAR),
                licence = #{licence},
                licence_origin = #{licenceOrigin}
            WHERE slug = #{slug}
            """)
    int updateBySlug(EolTraitResourceDbo dbo);
}
