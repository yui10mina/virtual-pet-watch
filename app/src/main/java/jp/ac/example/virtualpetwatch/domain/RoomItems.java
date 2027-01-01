package jp.ac.example.virtualpetwatch.domain;

/**
 * お世話を重ねると、ペットが部屋の小物を見つけてくる（決定 D9）。
 *
 * <p>成長ポイントの合計（{@link PetGrowth} と同じ値）から、いくつ目まで見つけたかを決める。
 * 点数も残りも本人には見せない。60 点は進化の番なので、小物は出さない。
 */
public final class RoomItems {

    /** 見つけてくる順。上から 1 つずつ増える */
    public enum Item {
        FLOWER(10),
        WIND_CHIME(20),
        DARUMA(30),
        SPINNING_TOP(40),
        LUCKY_CAT(50),
        CUSHION(70);

        private final int points;

        Item(int points) {
            this.points = points;
        }

        /** この小物を見つける点数 */
        public int getPoints() {
            return points;
        }
    }

    private RoomItems() {
    }

    /** その点数までに見つけた小物の数（0〜6） */
    public static int countFor(long points) {
        int count = 0;
        for (Item item : Item.values()) {
            if (points >= item.points) {
                count++;
            }
        }
        return count;
    }

    /** count 個見つけたとき、その小物は部屋にあるか */
    public static boolean has(int count, Item item) {
        return item.ordinal() < count;
    }
}
