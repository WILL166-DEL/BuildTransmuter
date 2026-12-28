package dev.buildtransmuter.core;

/**
 * Turns a fingerprint plus material data into a tier, a quality (0 to 1) and a point budget.
 *
 * <p>Score = 100 per material grade, up to 50 for size, up to 50 for complexity.
 * Every full 100 is one tier.
 */
public record BuildScore(Tier tier, double quality, long budget, double score) {
	/**
	 * @param counts            number of blocks per type
	 * @param values            material points per type
	 * @param grades            material grade (0 to 3) per type
	 * @param minMaterialShare  share of the build that must be at a grade for the grade to count
	 * @param tierMultipliers   points kept per tier; one number for each of the four tiers
	 * @param complexityBonus   extra multiplier for a perfectly complex build
	 * @param conserveValue     never pay out more points than went in
	 */
	public static BuildScore compute(BuildFingerprint print, int[] counts, int[] values, int[] grades,
			double minMaterialShare, double[] tierMultipliers, double complexityBonus, boolean conserveValue) {
		long points = 0;
		long[] atLeast = new long[4];

		for (int i = 0; i < counts.length; i++) {
			points += (long) counts[i] * values[i];

			for (int grade = 0; grade <= Math.clamp(grades[i], 0, 3); grade++) {
				atLeast[grade] += counts[i];
			}
		}

		int materialGrade = 0;

		for (int grade = 3; grade > 0; grade--) {
			if (atLeast[grade] > 0 && atLeast[grade] >= minMaterialShare * print.blockCount()) {
				materialGrade = grade;
				break;
			}
		}

		double sizeScore = Math.clamp(10.0 * Math.log(print.blockCount() / 8.0) / Math.log(2), 0.0, 50.0);
		double score = materialGrade * 100.0 + sizeScore + print.complexity() * 50.0;
		Tier tier = Tier.byIndex((int) (score / 100.0));
		double quality = Math.clamp((score - tier.ordinal() * 100.0) / 100.0, 0.0, 1.0);

		double multiplier = tierMultipliers[tier.ordinal()] + complexityBonus * print.complexity();

		if (conserveValue) {
			multiplier = Math.min(1.0, multiplier);
		}

		return new BuildScore(tier, quality, (long) Math.floor(points * multiplier), score);
	}
}
