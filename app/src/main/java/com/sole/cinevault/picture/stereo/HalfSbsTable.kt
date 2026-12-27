package com.sole.cinevault.picture.stereo

/**
 * CineVault's own numbers, made by tools/stereovision/fit.py from generated scenes: 144 kinds of place x 20
 * small weights, one byte each, 128 is zero. Least squares, not a neural network; no third-party data or model.
 */
internal object HalfSbsTable {
    const val PLACES = 144
    const val WEIGHTS = 20
    const val SCALE = 0.401783f
    const val BASE64 =
        "f4B/f36AgH1+foB7foCAfX+Af3+BgnuDeoyFeoBkhnB5jYV4goF7hoGEeIV8hYJ7fnKDdHyFgXuBhHmFgYJ6hnuJj3p/b4NweoqReYGCeYWAg3aFfIqQe39y" +
        "g3R7i5F7gYJ2hYGCcIR9jIl/gm+EfHyLiX+BgnGEgIR9goCCkH99c4JqgYCNgH6HfYN/fIiBhIORfX15gXKBf5V6fYd/hIF3jH6BiI97gHODfX6Gknl/iH6D" +
        "goaAiX18nHSFZ4VoeIuPeIKBgIt9d559in2sbIF5goSFfpxucJWGh4RluGqEh6hyhIl/kH55zHhyqXp9g4F6h3iOh3aCY4Zwd46GdoOBe4eCgnqHeI2GdoFk" +
        "hnB5jYV4gYF7hoSAe4h2j4V1g1+Hb3aPhHeEf3yGgYJ6hnyJj3p/b4Nve4mReoGCeYaAg3iEfYmSfH5zgnJ7ipR6gYJ3hYGDdIR7jY96gGyEdHqMj3yBgnWF" +
        "goR/g31+knt/dIFtfYGMfoCIfoOCeoWCf4aTfoF4gXJ7g5R5fot4h4R1gIKAkpJ7gXGDd3eGmH9/kmuGhYR6inSLnniPVolka55yhYh3jYGMaJ91hYKzdYFb" +
        "iXp7n3N5cpSKhJVLtml8cqRsh5N8j3t1m350tV2GgoF6h3iNh3aBZIZweY2Gd4KBe4eDgXqHeI2IdoFlhnB4jYd4g4F7hoOAe4d3j4V2gmCHb3iOhHiCgXyF" +
        "gIN6hXyIkHp/b4NveoqSeYGBeoaAhHmFfImUe350gnF7ipZ6gIJ5hYGDdoR7jZJ4f26EcXuLk3yAgneEgYR+g359k3x9dYFtgICPen6IeoWBfYOCgoCXfoB4" +
        "gW56g5J7fot5hYN6goF/ipl4gXCDbHSLk4WBjXOFgn17kYCHoGt/S41we6tvd4J0joeLeH56hn7IgIZGjm12s0mHc42keZNvrG14cc1ijzyUmoulVY9ks2l7" +
        "g4F6h3iOiXaBZYZweYyHd4GCe4aCgXqHeY2KdoFnhXB4i4l4goJ6hoOAeod4jod1gmKGb3eNhneEgHuGgYN6hXyIkXp+cYJue4mUeoGCeYWAhHuEfIiWe311" +
        "gW98iZl7gIJ6g4CEeYR8jZZ3fnKCcXqJmHyAg3mDfoR/g4J8lXx7d4FrhH+QfHyIe4R/gn6Cg3ybfnx4gGx+g5F9fot5hICBf4OBgZ96fnGCaHeQkYWBiHmC" +
        "goB7jHt/oXOGTYxpeqhxgH96h4WGiG6HeHXUc5k6k4SAs0R6a4acfoeGZIZweP9YoBWgpX7dEJBuiod9goF6hniNinaBZYZveYyIeYKCfISCgnqGeoyMdn9q" +
        "hHB5iYx5gYN7hIGBe4d6jIl1f2mFb3mIiXmDg3yEf4R7hXyHknp+cYJue4mVeoCCeoV/hHyEfYeXfHx3gW58iJt7gIJ6g4CEfYR+i5l5e3WBb3uInHyAg3yA" +
        "f4J9g4J/lH18d4Fqg36Qfn2HeoR9hHyCg3qZf3t5gGqDg5CAfoZ8gn+Ee4N/f56AfHWBaX2QkoKBgH2AeoF2g32Pp3aKT4tqc6Jrhn50foN8iYN4gW+vcIVW" +
        "i356j0yQfISEfn+AiHWIZblnikmOeHa0PqdwmGuBgoJ7hniMineBZoVueYyIeoGCfIOBg3yFe4uNd35shHB6io15gYN8g4GDfoV9iYt4eWyDbHyHjHuBhH6D" +
        "gIR7hH2Gk3t+coJte4iWeoCDeoR/hHyEfoeYfHx2gW58iZ16gIJ7g3+FgYJ/ipt9eXWBbXyLnXt/gn6BfoV8g4J9kn57doFqg32Of32HfYN+hHqEg32ZfXt6" +
        "gG2Df5Z8foV7g36EfoKAgJl/f3mBcIGImXx+gX6Be4F+enqSiIiNWYhlc5ZziX6AfIJ4ioR9gHqYbnxrhHR7hXOEfoh+hH+CgYJ+b6NsgWiGfHacc3t+hYGA" +
        "goJ7hXmMiniAZ4VveYyJd4GCe4aBhHyEe4mOeX5thG97i415gIN8g4SIiIV9goZ9dnqAc32ChXyDiIeEgIR8hHyHk3t+c4Jte4iWeoCDeoR/g36DfoeYfHx3" +
        "gW18iJ17f4J7g3+EgYGCjp6Cc3KBZ3+NoH9/gX2BfoV6hIJ+kn57doFpg32OgH6FfYN+hHuDg4CXfHt6gG2DfZd+fYV8g3+Cf4CCh5d9fnqAcH6BnX5+g32B" +
        "fIJ2fHaOgYyJZ4VnfImNhnuEe3t9h3yHeYt3f4FohXR+e45ye4SKfH2EgoB2mnJ9gl+IfH50nmx+g4CCgoF7hnmMiXeBZYZveI2JdoKBe4aCg3uEeYmMen9q" +
        "hG96jIt3gYJ7hoKDfIR5iIp6f2mFb3qMiHaBgXyGgIN8hXyHknp+coJue4mWeYCCeYWAg32DfYeXfH13gW58iJt7f4J6hICFf4J8h5l/fHeBbnuMnHl/gXqD" +
        "fYl6hYF9lHp8d4FshXuSfn2Ff4F+hXqDgoOUfXt4gGyCe5l/foV9goGCfoF/j5CBe3aBaoB/oX5/g3mDfX90gXaKdoaCbYRwhHixcnOPdIZ7hYJ/eZVUioRd" +
        "iYGBbq1xeo1/eHOVaYB0rz+riUuNeYZjumV/goh2g4F7hniMiHeCZYZweI2IdoOBe4eCgnqGeYuKeIFnhXB5jYl2goF6h4SAe4Z2jYd3gmKHb3iOhnaCgHuH" +
        "gYN8hXuHkXt+cYJue4mUeYGCeoWAg32EfYeVe312gW98iZl6gIJ5hX+DfIJ8h5d/fXOCcHuNl3iAgXiEfYl3hYJ7mHp8d4BrgnuRf36EgoB+iHmEfoeQfH12" +
        "gW6CfZl8f4KAgoOGe4N2kY+EfXSBZ4GBo3t/gHuCf3eFh4KtdHl5SI51g4OfYn9+epZxhZh+dbdDe6AwloBzgMl8h4VvhHCKin164QuOog+ho3R5+1qEhGiG" +
        "g4F7h3eNh3aCZIZweY6HdoKBe4eDgXuGeIyHd4Flhm95jYZ4gYF7hYSAfIV3j4V4g2CHb3ePhHaDgHyHgYN7hXuIkHp/cYNve4mTeYGCeYaAgnuFfImUfH10" +
        "gnB7i5Z5gIJ4hYCCeYR7ipN+fm6DcXuOk3mAgnaEgId6hH2BkX1+d4Frf32PgICEgYB+inmGfIWRen54gW+CgJeAgH2DgICNdIZ3ipOCfnOCboGHmniCe4CB" +
        "gIKIiIGUgnJ2ZIZ2hXatYoGGepZtkJp4gLFNi4JEj3OEgMCAi3iDdGa6bnmLoE+TjECSkntux2ySb61pg4B6h3eOiHaCY4Zwd46GdoOAe4eDgXqHeI2Gd4Jk" +
        "hnB4jYZ3goF6h4R/fIZ2j4V3g1+Hb3iPhHeDgHyGgYJ7hXuJj3p/b4NveomReYGCeYWAgnmFfIqRfX5zgnJ7i5N6gIJ2hYGCdYV7jJB9f2yEdHuNjnqBgnSE" +
        "foV8g3+CkX5+dYFrgX+MgH6EgYF+inmHe4SVeoJ3gXGBhZh/gniEgICTbYh5hZN+f3KDeYGOlHmCd36BgYSKiXiPhW98bIR0g3arZIOHepdyl4SAe512gn9c" +
        "iHaIhK95jGWfcnS4X4J9eJSGgZB9iYJwpnKTTLJlhIB6h3eOh3aCY4ZweY6Gd4KBe4aDgXuGeI2FeIJkhnB4jYV3g4F6h4OBe4Z4jYR3gWSGcHiNhHeDgXuH" +
        "gIJ6hXuKj3qAboNweoqQeYGCeYaAgneFfIqRe39yg3R7ipF6gYJ2hYCCc4J9jIqBgG2EeX6Min9/g3OBf4Z+gn+BkH9+coJofYWKgoGCgoB+h4GEgH+UeX92" +
        "gXGChZN8f3qIgX+KfYR+hZJ4gHKDf4CJkHmBeYl/gIKFh3yJjXqEXodjf4mOe4GAhIh1lImHfoKUcoJ1g36KgKZwfnOle3Kmfnx8fM96hop+i4WHpXeCZ7tm"
}
