package com.sole.cinevault.picture.stereo

/**
 * CineVault's own numbers, made by tools/stereovision/fit.py: 144 kinds of place x 20 small weights, one byte
 * each, 128 is zero. Least squares, not a neural network and nobody's model. It learned from six textures that
 * are CC0 or NASA public domain (named in fixtures.py); none of their pixels are stored here.
 */
internal object HalfSbsTable {
    const val PLACES = 144
    const val WEIGHTS = 20
    const val SCALE = 0.299477f
    const val BASE64 =
        "foKCf3yDg3t8gX96fIOEe3+Cgn9+hHyBe4iLenyBf3t7iox7gH9/gIGDcoV/iH2Efoh+hX+IfoSCgnOGgX99gXaOqnR/gn96dY+tc4GAe4N9gH+AepGfe32LfYF4kKR4" +
        "gIF9gn6CdId9j4x/f4p+hnuNkYGDg3ODhX9xiXWNu3WBdIFqdpG8coV/coqEd32Fdo2/c4SAf3V0lL1xhH13iIJcrnx+jKt6g4V/g36Rqnt3kn98iH10j3mJsm92ZoRa" +
        "eZa9cYV+bo2KfHGNc4PMbINzgWRwmLlshIB0jo5avVx9hcJ8f3mBeYCbq3pmo3GBfoB/gHqLl3d8gX93eYmaeYCAgH99hHyCe4qPeHuDf3h6iJF8gH+CfoGAeoV5iZV1" +
        "e31/cHiGnHaDf3qDgIB9gHSNq3iBg394c5GwcoJ/eoN+f4CAeJOie32LfX90kal3goF9gH6AeIV5lpp4eYl9fXaLp3yBg3WAhH51h3iIvXF/doJzdZa4bIR+c4yGdnqG" +
        "donEcoR+gHdynLRtg4F0jINomHqAj7R1goCAe3WTtXR3knSGioFzinl6uHF6aINfcqOpbod5c5CEgXKHf3HZbINqhGZqsaRuhHp2kItmlmqCbPFwiG+EdXawqXNrpFuX" +
        "fYCCf3qLlnd9hH54eImbeoCAgn19gn6Beo+Ud3uEfnl5h5t7gH+BfYF/e4R5jJpyfH9/c3eFpHaDf3mCgH9+gXWOq3OAgIB7dpGtcYB/fIN+fYN/dpOne32Ifn13k651" +
        "f4N+fn58foJ4lqJ0eod+e3WLrHqCg3p9hn93hXaDvXSBcoJwdpqwb4N/dIuEeHiEe4PGcoF3gndyo6lwg4F2ioJzhn+Bh791f39/d3CfrXh/inGGioV0iHpyt3B4bINj" +
        "eZ2bbYCAdJGDhXSEhGPPa4NphGxqs4xugYB1k4R5enyIYPZjimSHdWzDk3lwnVqWfYCBfnuNmnl9hH54eYebe3+ChXx6g4F/e5OXeHyFfnx6h51+foCGen5/foJ6kZly" +
        "e4J/dniCpXqCgH5+foB/fneLr3iCgX93dZOvdIF/fYB8fIV+eJGvfH2IfXx4lLF2gIOBe3t6hIB5mqd3eYp9e3iLsXuCg395hIB2hHiCuXWBc4J0c5ytaoV9doyEe3uC" +
        "en+9doN1gndyp55wgoB3ioF4foF/gcR4fX2Ac3CoqHuDhHOEhIpwioBovmx3doBnd6CWboF6eI+DgXmEg2fEZYNrhXVqroJvgYJ0koGCeH6HYNdqimCHb2PHeYZ9immN" +
        "fH+DfXuOnXh8g355e4mfe36BhHx5god8fJWdfHyHfnt7i6KAfYOIeXqAhn9+lpd1eIZ+eHqCpYF/g4h5f35+f3aPsnaAfYB4d5Wxc4B9fn96eoh7eZGyfn+Ffn18mLB3" +
        "fYKEeXd6hn16nKx+e4p9fX6QtH5/goJ1hIJzhXeAunV+c4Jud5yrcIN7dIqEe3qDeYCzdoJ3gXR0np1zgoB2iX98e4J/grV7fniBdnWloXmCgHWDhoRyi3l0smt/cYJl" +
        "bJyWb4l3eI6EgHqFgG20bH9xgmtrooF4hn14jH+Gd4KKZLhvf22EcWu0d4KEfHaIfH+EfHuOoHl9g355eoyien2AhHx5hIp6fZKefXyEf3t9kaN/e4SLenuDin1/k5t8" +
        "dIF+cXyLoIB+hIt8f35/fnWOsXWEf4B3dJKxdIB+f395e4V6e5Oxf4KDf3t9mLF8en+EeXZ6g3iAmrCFfYV+fYKasYJ6foJ1hX9zh3iGsXR8dYFtd4+ucIR/coqEenaG" +
        "d4aqc354gW10kaBzhX10iYB7fIB7iKl7g3qBeHmXo3mAf3eBiIB0ineCpHB3cYFhdJCfboh5c46FgnSKe3eqa3d6f2Vwj5F0iXt3i4CEfIR+c6Nsgn+AgG+UkHGEfHiH" +
        "fIGHe3yMnXt8hX57e46eeX2Ah3x6hIp5fJGhf3yEfnx9k559eoWMe3+HjX98i5h+cX9/cX6Ql3x/iI+Bf35/fnaSrnaDf4B3d4+xdX9+f4B5f4N4fJixe4ODf3x7krR+" +
        "enyFenl+gXOEmrGEe4V+e4CasoZ3eoR5hX11iHOSqHKAdIJvd4W1cIV/comDfXeGdY6bdn17gGx4grByhH1yiYB+eYB5lp16g3mBd3uJrnmAe3mCh310kHaPknB3dIBh" +
        "dnyxbIp/cYuGgXiKcouNeHd5f2N5d7VoiIBujYN+foNuj4l4iYV+enZ0rGqCg3WGfYGEe3uJnXt8g395e4+ed3yAg358g4h4e4ugf3yHfnp8lp57eoKIfH+Ch3h6gaOB" +
        "eIZ+d36YmXV7gIh/f36AgHaUrHGCfoB6d4qxdn9/f4B7goN3e5mweICFf355kLJ+fHuHfH2DgnJ+j7N/e4t9fXqbrn56eYd9hHt0iXSbqXF9c4JweoC+coSAc4eDfnqG" +
        "dJqYdYF6gXR7erp0g393hYCAeYB4oJt8f3qAc36AuXqBfHuDinZ/i2yggXh9cIJhe3C+boaEcYeEf3yKbZx9en54gW5/acNphYFzh4J8foJsr26Mf3mAaohfxm+BhnGD" +
        "f4GGe3qHmHt9hH54e46ceH2AgX9+gIV5e4aefn2Ffnx7lJp3e4KBf4GAf315gqF8e4F/dXqSnXJ/fX6CgX5+gHaTrnKBf4B5dYyydYB+foF9g4J5epWvdn2Ifnt3kq59" +
        "fXyGf4CDf3Z4i7F7eop9fHmaqXZ9eYOBgn52iXeap3F8dYFvfHzFc4SCcoWCgHeIc6CgcYF4gXV8esN2hH16g4GEdYNypaZ6fnyAc4GAxnWCeXyFhXt9jnKchnF7cYJp" +
        "eHLDbImEcIiEfn2KZqd1e4V0gnB/YdRnh4RzhH6CdYdlyXSIiWmFcYlY6mKCg3CEfoGDfXqIl3t8g354eoyYdn5/goCAfoR8e4eWfHuDfnl6j5Z2fYJ9goKAe4F4hJ93" +
        "e39/c3iNn3CBfnmFgX9+f3SRrHOAgn96do6wdoF+fYF/g4B7d5Ktdn2Hfn12lKp7f32BgIGDfHt2ial7e4Z+eXmWpXV/fHyEhXx2iHSbrnKBb4Ntd4XDc4V9dYeCgXOL" +
        "cKCrboZ5gXZ5f8lzhnp6hX2KcoNynbJ7gX9/dICHxXCDcYSFiXt7j2uhi3N+a4NjeXnIbop+dIiDfX2NZ6t/dYN3gXF/YeNniIJ0g3GaY45tvpSAiW6EcYhX/2GHenp9" +
        "f4CBfnuIl3l8gn93eoqbd3+BfoGAf4J+eoiPfHuCf3h7ipF4foR7goKAe4N4hZd3e31/cHiKmnOCgHiGgX99gXaQrHGAgIB7dJGudYJ9fIKAg399d5Cod32Jfn93lKV6" +
        "f399g4CDeH13i6V7e4d+fXmWn3V/gHSJhH50iXWWsnGAcYJvdoq+c4Z9doaDfnSJcKCxcIZ4gXR0i8h2iHV7hHaUcIR3lrF4gYN/fX6Lt3OGaJp7hoJul3GUoWx9a4Ng" +
        "eH7NbYiBbomGfXOPZ6yVdYFwgmh9cuhriH9xhGmqVJR1s6x5hXKDc4Bt6nKOZp5pf4CAf3qJlnh9gH93eYmbdoCAfoF/gICAfImKenuBf3p7iY15f4R7goCBfIJ7h4Z7" +
        "eoF/eHuGinqAhXeFgIF9gXWMqHSBhH97dI+tcIJ+eoV+gX9/eZCgen6Jfn94kqF7f4B8g4GCeH96i5N/fol+hHyQkX6AgnKJh31xinOTunF/dIFseIzAdoR/coeEenmJ" +
        "dZa4b4J/f3Z3jL51hXeAhHOXeX1/kqp9hId/gnuMrHuFW7N5iIBvkXeRsW10aYNje43Gaod8cY2GfG+RbZ62bYRwgmR1gtdsh4FximOpY4t/o6t4goN/eneCxYCSUcRX"
}
