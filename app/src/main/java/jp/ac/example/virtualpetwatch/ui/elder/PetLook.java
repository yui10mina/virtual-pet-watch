package jp.ac.example.virtualpetwatch.ui.elder;

import androidx.annotation.DrawableRes;
import androidx.annotation.StringRes;

import jp.ac.example.virtualpetwatch.R;
import jp.ac.example.virtualpetwatch.domain.PetSpecies;

/**
 * ペットの名前と 4 つの顔。種類と、育ったかどうかで決まる。
 * 絵は docs/ui-proposal/characters の SVG から変換したもの。
 */
final class PetLook {

    final @StringRes int name;
    final @DrawableRes int normal;
    final @DrawableRes int happy;
    final @DrawableRes int hungry;
    final @DrawableRes int sleeping;

    private PetLook(@StringRes int name, @DrawableRes int normal, @DrawableRes int happy,
                    @DrawableRes int hungry, @DrawableRes int sleeping) {
        this.name = name;
        this.normal = normal;
        this.happy = happy;
        this.hungry = hungry;
        this.sleeping = sleeping;
    }

    static PetLook of(PetSpecies species, boolean grown) {
        switch (species) {
            case MOCHINOSUKE:
                return grown
                        ? new PetLook(R.string.pet_name_kagaminosuke, R.drawable.pet_kagaminosuke_normal, R.drawable.pet_kagaminosuke_happy,
                        R.drawable.pet_kagaminosuke_hungry, R.drawable.pet_kagaminosuke_sleeping)
                        : new PetLook(R.string.pet_name_mochinosuke, R.drawable.pet_mochinosuke_normal, R.drawable.pet_mochinosuke_happy,
                        R.drawable.pet_mochinosuke_hungry, R.drawable.pet_mochinosuke_sleeping);
            case CHANOMARU:
                return grown
                        ? new PetLook(R.string.pet_name_macchamaru, R.drawable.pet_macchamaru_normal, R.drawable.pet_macchamaru_happy,
                        R.drawable.pet_macchamaru_hungry, R.drawable.pet_macchamaru_sleeping)
                        : new PetLook(R.string.pet_name_chanomaru, R.drawable.pet_chanomaru_normal, R.drawable.pet_chanomaru_happy,
                        R.drawable.pet_chanomaru_hungry, R.drawable.pet_chanomaru_sleeping);
            case YUZUPI:
                return grown
                        ? new PetLook(R.string.pet_name_yuzubasa, R.drawable.pet_yuzubasa_normal, R.drawable.pet_yuzubasa_happy,
                        R.drawable.pet_yuzubasa_hungry, R.drawable.pet_yuzubasa_sleeping)
                        : new PetLook(R.string.pet_name_yuzupi, R.drawable.pet_yuzupi_normal, R.drawable.pet_yuzupi_happy,
                        R.drawable.pet_yuzupi_hungry, R.drawable.pet_yuzupi_sleeping);
            case SHIZUPO:
                return grown
                        ? new PetLook(R.string.pet_name_namipo, R.drawable.pet_namipo_normal, R.drawable.pet_namipo_happy,
                        R.drawable.pet_namipo_hungry, R.drawable.pet_namipo_sleeping)
                        : new PetLook(R.string.pet_name_shizupo, R.drawable.pet_shizupo_normal, R.drawable.pet_shizupo_happy,
                        R.drawable.pet_shizupo_hungry, R.drawable.pet_shizupo_sleeping);
            case HANAMOKO:
                return grown
                        ? new PetLook(R.string.pet_name_mankaimoko, R.drawable.pet_mankaimoko_normal, R.drawable.pet_mankaimoko_happy,
                        R.drawable.pet_mankaimoko_hungry, R.drawable.pet_mankaimoko_sleeping)
                        : new PetLook(R.string.pet_name_hanamoko, R.drawable.pet_hanamoko_normal, R.drawable.pet_hanamoko_happy,
                        R.drawable.pet_hanamoko_hungry, R.drawable.pet_hanamoko_sleeping);
            case KINAKOTA:
            default:
                return grown
                        ? new PetLook(R.string.pet_name_kinakowan, R.drawable.pet_kinakowan_normal, R.drawable.pet_kinakowan_happy,
                        R.drawable.pet_kinakowan_hungry, R.drawable.pet_kinakowan_sleeping)
                        : new PetLook(R.string.pet_name_kinakota, R.drawable.pet_kinakota_normal, R.drawable.pet_kinakota_happy,
                        R.drawable.pet_kinakota_hungry, R.drawable.pet_kinakota_sleeping);
        }
    }

    /** 生まれる前の卵の絵 */
    static @DrawableRes int eggOf(PetSpecies species) {
        switch (species) {
            case MOCHINOSUKE:
                return R.drawable.pet_egg_mochinosuke;
            case CHANOMARU:
                return R.drawable.pet_egg_chanomaru;
            case YUZUPI:
                return R.drawable.pet_egg_yuzupi;
            case SHIZUPO:
                return R.drawable.pet_egg_shizupo;
            case HANAMOKO:
                return R.drawable.pet_egg_hanamoko;
            case KINAKOTA:
            default:
                return R.drawable.pet_egg_kinakota;
        }
    }
}
