package io.github.brainage04.simpletpa;

import com.google.common.collect.ImmutableMultimap;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import java.util.UUID;

/**
 * Verified Mojang player profiles (UUIDs and Mojang-signed texture properties) used by the gallery
 * capture suite so every viewer and companion renders with their real Minecraft skin.
 */
final class GalleryRoster {
    private static final String TEXTURES_PROPERTY = "textures";

    static final RosterProfile BRAINAGE =
            new RosterProfile(
                    "Brainage",
                    "bfc42df4-5025-483f-8601-5ed1206d5f9b",
                    "ewogICJ0aW1lc3RhbXAiIDogMTc5NzA0NDQwNDk0MywKICAicHJvZmlsZUlkIiA6ICJiZmM0"
                            + "MmRmNDUwMjU0ODNmODYwMTVlZDEyMDZkNWY5YiIsCiAgInByb2ZpbGVOYW1lIiA6ICJC"
                            + "cmFpbmFnZSIsCiAgInNpZ25hdHVyZVJlcXVpcmVkIiA6IHRydWUsCiAgInRleHR1cmVz"
                            + "IiA6IHsKICAgICJTS0lOIiA6IHsKICAgICAgInVybCIgOiAiaHR0cDovL3RleHR1cmVz"
                            + "Lm1pbmVjcmFmdC5uZXQvdGV4dHVyZS84OWU2ZDliYWFmNzFmMDMxNmJmODRmNWFhZDUy"
                            + "NWRmNTY1NjE5ODBjZWFjMGVhNzZlMDRlMTk0NmM1MzBiMTczIgogICAgfQogIH0KfQ==",
                    "ubdcIPyxxa9vkvmorekcKkN50Y89phsiPuFJo6SmUsdERk7UDeQYw5RHP9GziPq97usVC0bL"
                            + "r+soDkahrT112hDNfUaZJMxsfAvbGpKLTl4xXZPadwYW0F/Fy+3sjn+L4GA1LvOAUMxa"
                            + "PzsNzdLBm5ZZNPoZjPCaBYje7FcdhwCfyFuUPY+z3lLTiqBR8Blu7N/p43qC7Qm76UEX"
                            + "VGwA35jo9h7jA5WZR/QWKDP904NVtw6g0eKr6TZG7nEPGK7/m1APfiWqG/F4JAnBiRhE"
                            + "miXG/VCzEFHIwgv1067YS5B5dE5ZLbUHVj740t0H78YE+mI1WfVVnRJT2x6u7fZx0m7R"
                            + "8KGhYG9YEPEqPKW3o2oR+3cv618KsmCl/aQbPKp0oWqoaRyx4LIguKvscnA1jCTKajOz"
                            + "5VH6xEddrlnmRlwHJ4YDMqVvlJpdkp0MiPeIcfDUukDCyqnouLVfRtsbZ5Ca1Le/PPoH"
                            + "9WXgvfZGDCdOEiwkup8fcpt3eFs8bQmj09OMXQICVBvY72yC5ij2ip5XHJQT1AF2Gs5h"
                            + "2c/eL8G5Ad7iJrOZMW4kdgHn4Z2JsW1S29c8H+ACB/fUDwxgaZ6TObHoRQrTe1zv1jZC"
                            + "h6VOKUeG5Ib8XKOedG2wIFN1cBAtShFfM3b/R5xKDxY0rLAb5nd7H60MkiZlsCgA/+U=");

    static final RosterProfile DELUXE_DAVE =
            new RosterProfile(
                    "Deluxe_Dave",
                    "660eaf4e-b108-4de9-9a37-c4d459ff27f5",
                    "ewogICJ0aW1lc3RhbXAiIDogMTc5NzA0NDQxMDQ5NiwKICAicHJvZmlsZUlkIiA6ICI2NjBl"
                            + "YWY0ZWIxMDg0ZGU5OWEzN2M0ZDQ1OWZmMjdmNSIsCiAgInByb2ZpbGVOYW1lIiA6ICJE"
                            + "ZWx1eGVfRGF2ZSIsCiAgInNpZ25hdHVyZVJlcXVpcmVkIiA6IHRydWUsCiAgInRleHR1"
                            + "cmVzIiA6IHsKICAgICJTS0lOIiA6IHsKICAgICAgInVybCIgOiAiaHR0cDovL3RleHR1"
                            + "cmVzLm1pbmVjcmFmdC5uZXQvdGV4dHVyZS8xYzZiZTNiMjEzYTIzZWQ4MGQ4YzliZGJi"
                            + "NmNhN2U1Yjg3M2IzZWQ4ZDk3MzNlZWMxZjcyZjE2YmIzYmUzZTIzIgogICAgfQogIH0K"
                            + "fQ==",
                    "gd518pVwoZbbGe2LsNq8MqhR4Oa5RcvWfCGM960uUitex60ZpmavWoukcx80nEgwtJpqzRnf"
                            + "6IvUtFpfccEkursLGAgDhlFW8bTW/qGPbQ09dkZWPniZ8iZ1ToO33wpR2XtPKzVsTYIM"
                            + "Z+cgZjudDcrI4X4ecwoAnfh6izt7e8DBj7EcmE8K0+reUZ8xTi4Cci7kvS7dRarsUjCS"
                            + "S89DaO6PUCX2AnlFhvVbgnqkUoQPQd4opIVL/ylZ1Pu/i6Ai3+lhayfDv4FUxF/0sQ/t"
                            + "ETlicwuANnkE4sPJqodZ6yX/iNMpYqXCJqJLIaTamyN6a6moppntNlKV5I0XTuAm9dLa"
                            + "KyAu5epNITsnct38NkTcBltbPhOlcqV5RA1o4hSdkLPKiueZ6N58yoUR0zbkTcq/GFrT"
                            + "qUaTqVCgxZt3ZDTnYdpESnx88ddvm+GXe+LryCHjXUTnLld8SRsHhiTKdBxR8T5om6G0"
                            + "B6GvP+kEgqbxCr6vsg8DEgW+rCS5Em/0cAhMlfUQLrQOP0lADdiiq6vWjLIo3cGXqiEt"
                            + "dng/LxCyJXpGHS81rUs5rqpDNKLsRUItO5zAvw20j2arImFk6LZPGU6ssEWerqx2efsM"
                            + "BNNzSjXEI7IHTOyoV4Uqmgk6thvQU7T90FOtobFeQzP0des3yzdRjN/4pDTO3ZegOow=");

    static final RosterProfile HYEONI777 =
            new RosterProfile(
                    "Hyeoni777",
                    "a9c60972-c7ce-4be7-940d-692b6dab5f62",
                    "ewogICJ0aW1lc3RhbXAiIDogMTc5NzA0NDQxNjc5OSwKICAicHJvZmlsZUlkIiA6ICJhOWM2"
                            + "MDk3MmM3Y2U0YmU3OTQwZDY5MmI2ZGFiNWY2MiIsCiAgInByb2ZpbGVOYW1lIiA6ICJI"
                            + "eWVvbmk3NzciLAogICJzaWduYXR1cmVSZXF1aXJlZCIgOiB0cnVlLAogICJ0ZXh0dXJl"
                            + "cyIgOiB7CiAgICAiU0tJTiIgOiB7CiAgICAgICJ1cmwiIDogImh0dHA6Ly90ZXh0dXJl"
                            + "cy5taW5lY3JhZnQubmV0L3RleHR1cmUvNmVlNjY1ZjFlNmVkOGZjMWIyNzRiYmYxZjQ2"
                            + "YzYzYmFiNDBmMGU1ZjkwZWYyZDFhOTUzZGEzYjg3OTlhZmIyMSIsCiAgICAgICJtZXRh"
                            + "ZGF0YSIgOiB7CiAgICAgICAgIm1vZGVsIiA6ICJzbGltIgogICAgICB9CiAgICB9CiAg"
                            + "fQp9",
                    "masIpSMbTJLlVlOHzWWiF5H2YncVOeeMhec7pPQ2S2lW88VdLD81ARdGrhxJH4s2Ag1VQ2UV"
                            + "g3bPkA+qJ73ldvU4H7tUkwecBLzom2cIkHvTk0WZzyfU7zQrWxqHZfSMJj0cvd0maBeN"
                            + "Tbuh8MtfK1ODKVRlYq+6v1DzRhCvFkLaIIJKv/kkCzVCJmqWb7Hw0/FTALd6dOdH8jkW"
                            + "K3n9sVetvlx3K5KZtZJXNoQTwgMyHNunpSayVDsKBpe/8P4a+TW35cv3ICilR75FcYDz"
                            + "L9vDpqTm2IX0XHmjttFfyIosWdyg8YaFS02TTRP4jiZkJufhWGX3fwf/o4glh5g6cxOM"
                            + "vth1pzuWTlu+lcYMRNQV6YNuFNEoUgmuYr66CMsESw6AZ+eN4+gy4tuJuDrEWNRrSsn/"
                            + "iQuhA8fehgNf8h3oI6yQOTwyD55V1EWeLKgbcSOnorhmUO0Fh+UZSNGdtML0/fWlrMxg"
                            + "15BDJmz4c6piMDgxv8nlg6rm2d81DPedbCzSwFCWf1CyH1GHBD/OUucwI7U/lGRYRpTu"
                            + "b1f8PwX9ypIU0L3YD279idg7Pkty6uHwP3MgswLII6sI/60CzEWUzZDxLSq6hU0Ox5ii"
                            + "pLxO17+JVQip+VAxFQifDzyV5bErZSymyInM6ijSvAU7bYQvAGXSHpTV3+yfoIB2bqg=");

    static final RosterProfile NINE_TAIL_DEMON_FOX =
            new RosterProfile(
                    "NineTailDemonFox",
                    "6e59967e-93e2-4e70-a5ec-ec23af86088e",
                    "ewogICJ0aW1lc3RhbXAiIDogMTc5NzA0NDQxOTkwNCwKICAicHJvZmlsZUlkIiA6ICI2ZTU5"
                            + "OTY3ZTkzZTI0ZTcwYTVlY2VjMjNhZjg2MDg4ZSIsCiAgInByb2ZpbGVOYW1lIiA6ICJO"
                            + "aW5lVGFpbERlbW9uRm94IiwKICAic2lnbmF0dXJlUmVxdWlyZWQiIDogdHJ1ZSwKICAi"
                            + "dGV4dHVyZXMiIDogewogICAgIlNLSU4iIDogewogICAgICAidXJsIiA6ICJodHRwOi8v"
                            + "dGV4dHVyZXMubWluZWNyYWZ0Lm5ldC90ZXh0dXJlLzMzMmY4ODUyZjhiZmMxNGJiNzcx"
                            + "NGNiYzU0ZGMxOWZhNjU2NzFkMDQxNjIxYzZiZDYxMzBmMGQxMWQ3M2Q1ZDMiLAogICAg"
                            + "ICAibWV0YWRhdGEiIDogewogICAgICAgICJtb2RlbCIgOiAic2xpbSIKICAgICAgfQog"
                            + "ICAgfQogIH0KfQ==",
                    "sByWjHDobjYYzs7MZx9rhX5+H0IJVrYiYm/uzionJEwqOGkZSQQHybKNoq6cpLxP2KXd3U9M"
                            + "oow3WjQwmDm6It+OllMyJuElAEa+SZBmnNT3bXa6k0yuXzBAo43IRHVDuLhzthzULjng"
                            + "/+kcpV3QlZEotQLwnXV6ComgUmlXNG3a2fzrIAFS9K2CwxILlWKtZplIUq2iqbXZBx1f"
                            + "tXUZBdBJRiA3JPa9tvn6M+shkBULnrHTd+g+h+aYb3kND3hP8VqM4nKKb7qrj4ru80Ez"
                            + "Zo+7b3fwJhXH4lTcoomosglIgnPKqzIlkRJurTN8NnEg+e20KTKvjnWe/g/Ba7kubAVl"
                            + "8UKz+TGTCGHv+IAJ17yL6tPEQuohunj++Iwj5vADfyq5aQBcx0DTENUHfueRl02Cuirr"
                            + "ByPZsdhcELoLa91owu53bGYdd8waavVArsYI+Ne5LgDT+MnaKa+yCBim3aIIi9hSpCz9"
                            + "JkZEyibNtq6pHhe4rNUzRmPPgwrrtE5CT+8miLph4uaKzarY+3ZWNEdul36b0zMF0e7r"
                            + "rHoHYPZBME3FeKDDTBVEuvIQf99zVZdQ3F9of9A+39PeCqsPCWnFMTSXQY+jS78ve+1f"
                            + "vfYzT/TWFbXI/Mm6qdJRJvPGMHSRlf01bmDVUq1j1XTtG1A/U1MLmJAXhJgfryn9laI=");

    static final RosterProfile GODS_BOOMM =
            new RosterProfile(
                    "GodsBoomm",
                    "a098934d-4bee-4807-9acd-c044f303432e",
                    "ewogICJ0aW1lc3RhbXAiIDogMTc5NzA0NDQxMzY1OCwKICAicHJvZmlsZUlkIiA6ICJhMDk4"
                            + "OTM0ZDRiZWU0ODA3OWFjZGMwNDRmMzAzNDMyZSIsCiAgInByb2ZpbGVOYW1lIiA6ICJH"
                            + "b2RzQm9vbW0iLAogICJzaWduYXR1cmVSZXF1aXJlZCIgOiB0cnVlLAogICJ0ZXh0dXJl"
                            + "cyIgOiB7CiAgICAiU0tJTiIgOiB7CiAgICAgICJ1cmwiIDogImh0dHA6Ly90ZXh0dXJl"
                            + "cy5taW5lY3JhZnQubmV0L3RleHR1cmUvMmM5NjA5MGEyNmI2ODIzYzY4MzQ1YTE0ODc0"
                            + "OTAyNWUzNzg4MGEzMDNlMzYwMWQyMGY0Zjc2MzkzYTg1ZDNiNiIKICAgIH0sCiAgICAi"
                            + "Q0FQRSIgOiB7CiAgICAgICJ1cmwiIDogImh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQu"
                            + "bmV0L3RleHR1cmUvMjM0MGMwZTAzZGQyNGExMWIxNWE4YjMzYzJhN2U5ZTMyYWJiMjA1"
                            + "MWIyNDgxZDBiYTdkZWZkNjM1Y2E3YTkzMyIKICAgIH0KICB9Cn0=",
                    "NXdJYv2ICIQTJk5gVnoqiztYPPPSLQKM7EJylKOdAKWsBChffplmADlj7Z7s5meHlmxM7w0J"
                            + "pMhN2h6KGhtoKOt1v1bkvhfXNInM8KzuypLG6Mt8e8OG0sVjvg8Rt1GIxee2/e03a3so"
                            + "OB/FF6tpM8TIcWcpWzGBOhYiV27LLYUjSeuzCKCafqPct+Af4G4XS1LuPsTHmx383nDv"
                            + "LDqbfgXt5GruHfWx3mgiIAsGfWLWTyBWS45J3UqZuaojc7h3iHUmdTFaMo/ifqUbkSo7"
                            + "+UbRHZ8WKeR4d4qd4Ta03L/9y6A1jkgVXmX0+U1jfTvaL29wMH8auxt5oZ043VgE8lnQ"
                            + "esGBS+KMrz7CU8w4uJfYRjVt4sc7ETEMnoMFTJQmIQBWeBzmNFeK3qWdNL1xM8OSvZUO"
                            + "TXjbIStPwpt0DN549DjuTwaAaGCWj256ZjM73r4EMS9FJABXjEe7qJyRCEbiBfFcasVs"
                            + "BIz3H8zZKYnqhDo3CAXVmlnboMsM2WTA1XL7B71FeVAovQl3h12QCZ95swMJJbsCd5nN"
                            + "WsCMCDEgL3sJK8rz1JWDQeR/bYWjV4rmnHjUWk6DqIoC4G+p7aY9nWeLYt/V0yUxWs71"
                            + "10pZJf4+XtZXvfBfQa3DwUo8bzNFAsUT7xKOnu5sqttYlMS+sVtCRnGWX42eCNkrZxo=");

    private GalleryRoster() {}

    record RosterProfile(String name, String uuid, String texturesValue, String texturesSignature) {
        GameProfile toGameProfile() {
            final ImmutableMultimap.Builder<String, Property> properties =
                    ImmutableMultimap.builder();
            properties.put(
                    TEXTURES_PROPERTY,
                    new Property(TEXTURES_PROPERTY, this.texturesValue, this.texturesSignature));
            return new GameProfile(
                    UUID.fromString(this.uuid), this.name, new PropertyMap(properties.build()));
        }
    }
}
