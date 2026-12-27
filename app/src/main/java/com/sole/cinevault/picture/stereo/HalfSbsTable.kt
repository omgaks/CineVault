package com.sole.cinevault.picture.stereo

/**
 * CineVault's own numbers, made by tools/stereovision/fit.py: 144 kinds of place x 20 small weights, one byte
 * each, 128 is zero. Least squares, not a neural network and nobody's model. It learned from six textures that
 * are CC0 or NASA public domain (named in fixtures.py); none of their pixels are stored here.
 */
internal object HalfSbsTable {
    const val PLACES = 144
    const val WEIGHTS = 20
    const val SCALE = 0.298677f
    const val BASE64 =
        "foKCf3yDg3t8gX96fIOEe3+Cgn9+hHyBe4iKenyBf3t7iox7gH9/gIGDcoV/iH2Efoh+hX+IfoSCgnOGgX99gXaOqnR/gn96dY+tc4GAeoN+gH+AeZKfe32LfYF4kKR4" +
        "gIF9gn6CdIZ9j4x/f4p+hnuNkYGDg3OChX5yiXWNu3SAdIFrdpG8cYV+couEd3yFdo3Ac4SAf3R0lL5xhH53iINcrnt+jKt6g4V/g36Rq3t3kn98iH10j3mKs292ZYRa" +
        "epe8cYV+bo2KfHCNc4PMbINygWNwmLlthIBzjo5ZvVt9hcN8gHmBeYCarHlmo3CCfoB/gHqLmHd8gX93eYmaeYCAgH99hHyCe4qPeHuDf3h6iJF8gH+CfoGAeoV5iZV1" +
        "e31/cHiGnXaDf3qDgIB9f3SNq3iBg394c5KwcoJ/eoN+f4CAeJOie32KfX90kap3goF9gH6AeIV5lpp4eYl9fXaLqHyCg3WAhH50h3iHvnF/doJzdZa4bIR+c4yGdnqG" +
        "donEcoR+gHdynbVtg4F0jINol3uAj7R1goCAe3WTtXR3knSGioFzinh6uXJ7aYNecqOqbod6c5CFgXKHf3DZbINqhGZqsaNthHp2kItmlmqCbPFwiG+EdHaxqXNrpFqX" +
        "fYCCf3qMlnd9hH54eImbeoCAgn19gn6Beo+Ud3uEfnl5h5t8gH+BfYF/e4R5jJpyfH9/c3eFpHaDf3mCgH5+gXWOq3OAgIB7dpGtcYB/fIN+fYN/dpOoe32Ifn13k651" +
        "f4N+fn58f4J4lqJzeod+e3WLrHqCg3p9hX52hXaEvXSBcoJwdpqxboOAdIuFeHiEe4PGcoF3gndzo6hwg4F2ioJzhn+Bh791f39/d2+grXiAinGGioR1iHpyt3B4bYNj" +
        "eZybbICAdJGDhXWEg2TPa4NphGtqtIxugYB1k4V6eXyIYPZjimWHdmzDk3lwnVqWfYCBfnqNmnl9hH54eYebe3+ChXx6g4F/e5OYeHyFfnx7h55+foCGen5/f4J6kZly" +
        "e4J/dniCpnqCgH59foB/fneLr3mBgH93dZOvdICAfYB8fIV9eJKvfX2IfXx4lLF2gIOBe3t5hH95m6d3eYp9e3mLsXuCg394hIB3hHiBuXWBdIJ0c5utaoV9doyEe3uC" +
        "eX++doN1gndyp59wgoB3ioF4foF/gsR4fX2AcnCoqHuDhHOEhIpwioBovmt2doBod6CWboF5eY+DgXmEg2fEZINrhXZqroJvgYJ0k4GCeH6HYNdqimCHb2PHeIZ9iWmM" +
        "fX+DfXuOnnh8g355e4mfe36BhHx5god8fJWdfHuHfnt7i6KAfYOJeHqAhn9+l5d1eIZ+eHqCpYF/g4h5gH5+f3WPsneBfYB4d5Wxc4B9fn96eoh7eZGyfn+Ffn18mLB3" +
        "fYKEeXd6hn16nKx+e4p9fX6QtH5/goJ1hYJyhXeAu3V+c4Jud5yrcYN7dIqEe3qDeoCzd4J2gnN0np1zgoB2iX98e4J/grZ7fniBdXaloHmCgHWDhoRyi3l0smt/cYJk" +
        "bJ2Xb4l3eI6EgHqFgW60bH5xgmtrooF4hn14jH6Gd4KLZLdvf22EcWuzd4KEfHaIfH+FfHuOoHl9g355eoyien2AhHx5hIp6fZOefXyEf3t9kaN/e4SLenuDin1/k5t8" +
        "dIF+cXyLoIB+hYt8f35/fnWOsnWEf4B3dJKxdIB+f395e4V6e5Oxf4KDf3t9mLF8en+EeXZ6g3iAmrCFfYV+fYKasYJ5foJ1hX5zh3iGsXN8dYFtd4+ucIR/cYqEenaG" +
        "d4aqc354gW10kKBzhX10iYB7fIB7iKl7hHqBeHmXo3mAfneBiIBziniCpHB3cYFhdJCfbYh6co+FgnSKe3epa3d6f2Vwj5F0iXt3jICDfIR9c6Nsgn+AgW6TkHCEfHiH" +
        "fIGHenyNnXt8hX57e46eeX2Ah3x6hIt5fJGhf3uEfnx9k559eoWMe3+HjX98i5h+cX9/cX6Ql3x/iI+Bf35/fnaSrXaDfoB3d4+xdX99f4B5f4N4fJixe4ODf3x7krR/" +
        "enyFenl+gXOEmrGEe4V+e4CasoZ3eoR5hX11iHOSqHKAdIJvd4W1b4V/cYmDfXeGdY6bdX17gGx3grFyhH1yiYB+eYB5lp56g3mBd3uJr3mAe3mCh310kHWPknF3dIBh" +
        "dXyybIt+cYuGgHiKcouNeHd6f2N5d7ZoiIBujYN+foRuj4h4iIV+eXd0rWuCg3WGfYGEe3uJnXt8g395e4+fd3yAg358g4h4e4uhf3yHfnp8lp57eoKIfH+Dh3h5gaOB" +
        "eYZ+d36YmXV7gId/f39/gHaUrHGCf4B5d4qxdn9/f4B7g4N3e5mweICFf355kbN+fHuHfH2DgnJ+j7N/e4t9fXqbrn16eYd+hHt0iXSbqnF9c4JweoC+coSAc4eDfnmG" +
        "dJqYdYF6gXR7erp0g393hYCAeYB3oJt8f3qAc36AuXqBfHuDiXZ/i22ggXh9b4Jhe3C+boaEcYeEf3yKbJx9en94gW1+acRphYFzh4J8foJsr26Mf3mAaohexm+BhnGD" +
        "f4GGe3qHmHt9hH54e46ceH2AgX9+gIV5e4eefn2Ffnx7lJp3e4KBf4GAf315gqF7e4F/dXqSnXJ/fX6CgX5+gHWTrnKBf4B5dYyydYF+foF+g4J5epWvdn2Ifnt3kq59" +
        "fXyGf4CDf3Z5i7F7eol9fHmaqXZ9eYOBgn52inebqHF9dIJvfHzFc4SCcoWCgHeIcqCgcoF4gXV8esR2hH16g4GEdYNypaZ6fnyAc4GAxnWCeHyFhnt9jnGch3B7coJq" +
        "eHHEa4mEcIiEfn2KZ6d1e4V0gnB/YdRnh4RzhH6CdIdlyXWIiWmFcYlX62KCg3CEfoGDfXqIl3p8g354eoyYdn5/goCAfoR8e4eWfHuDfnl6j5Z2fYJ9goKAe4F4hJ93" +
        "e39/c3iMn3CBfnmFgn9+f3SRrHOAgn96do6wdoF+fYF/g4B7eJKtdn2Hfn12lKp7f32BgIGDfHt2iap7e4Z+eXmWpXV/fHyEhXx2iHSarnKBcINtd4TDc4V+dYeCgnOL" +
        "cKCrboZ6gXd5fspzhnp6hX2KcYNynbN7gX9/dICHxXCDcYSFiXt7jmuiinR+aYRjeHrHbot9dIeDfnyNZ6t/dYJ3gXB/YeRmiIJ0hHGaY45tvpSAiW+EcYdX/2GHenp9" +
        "f4CBfnuIl3l8gn93eoqbd3+BfoGAf4J+eoiPe3uCf3h7ipF3foR7goKAe4N4hZd3e31/cHiKmnOCgHiGgH99gXaQrXGAgIB6dJGudYJ9fIKAg399dpCod32JfX93lKV6" +
        "f399g4CDeH13iqV7e4d+fXmWn3V/gHSJhH5ziXWWsnKBcYNvdou+c4Z8doaEfnSJb6CxcIZ4gXR0i8h2iHV7hHaUcIR3lrF4gYR/fX6LtnOGaJt6h4Jul3CVomx9bINg" +
        "d37ObYiBbomGfXSPZ6yWdYJwgmd9cehriH9xhGiqU5V1s6x5hXKDc4Bt6nKOZp5pf4CAf3qJlnh8gX93eYmbdoCAfoF/gICAfImKenuAf3p7iY15f4R7goCCfIJ7h4Z8" +
        "eoF/eHuHinqAhXeFgIF9gXWMqHSBg397dJCtcIJ+eoV+gX9/eZChen6Jfn94kqJ7f398g4GCeH96jJJ/fol+hHyQkH6AgnKJh31xi3OTu3F/dIFreIzAdoR/coeEenmJ" +
        "dZa4b4J/f3Z3jL51hXeAhHSXeX1/kqp9hIZ/g3uMrXuFW7R5h4FvkXeQsW10aoNje4zGaod9cI2Ge2+RbZ62bYNvgmR2gtdrh4FximOpZIp/o6p5gYN/eneCxICRUcVW"
}
