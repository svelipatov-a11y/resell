package ru.perekup.core;

/** Схемы обмана. clues видны в чате, proof открывается проверкой на встрече. */
public enum ScamType {
    NONE("", new String[0]),
    FAKE_MONEY("Купюры напечатаны на обычной бумаге, водяных знаков нет!",
            new String[]{"«Оплачу только наличкой, крупными»", "«Давайте быстрее, в темноте, я спешу»"}),
    GRAB("У него за спиной заведён эндер-жемчуг, а кошелька вообще нет!",
            new String[]{"«Дайте сначала подержать в руках»", "«Деньги у друга, он за углом»"}),
    SWAP("Вещь, которую он предлагает в обмен, оказалась муляжом!",
            new String[]{"«Часть суммы отдам вещью, она дороже вашей»", "«Обмен выгодный, не пожалеете»"}),
    PHISHING("",
            new String[]{"«Оформил доставку, перейдите по ссылке за деньгами»", "«Ссылка: perekup-dostavka.bad/pay»"});

    final String proof;
    final String[] clues;

    ScamType(String proof, String[] clues) { this.proof = proof; this.clues = clues; }
}
