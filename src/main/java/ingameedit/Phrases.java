package ingameedit;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * Picks the words of one edit. Another seed gives other words. A phrase has a part before the hit and a part on the hit,
 * separated by "|". %s stands for the name of whoever was beaten.
 */
public final class Phrases {
	private static final Map<Moment, String[]> GENERAL = new EnumMap<>(Moment.class);
	private static final Map<Style, Map<Moment, String[]>> BY_STYLE = new EnumMap<>(Style.class);
	private static final Map<Style, String[]> INTRO = new EnumMap<>(Style.class);
	private static final Map<Style, String[]> PAUSE = new EnumMap<>(Style.class);
	private static final Map<Style, String[]> OUTRO = new EnumMap<>(Style.class);
	private static final Map<Style, String[]> HYPE = new EnumMap<>(Style.class);
	/** Moments that mean the player beat someone or something. The style's phrases are for those. */
	private static final Set<Moment> WINS = Set.of(Moment.KILL, Moment.PLAYER, Moment.BOSS, Moment.MACE, Moment.MANUAL);

	static {
		GENERAL.put(Moment.KILL, new String[] {
			"%s|DELETED", "BYE BYE|%s", "%s|WHO?", "SORRY|%s", "%s|GONE", "NICE TRY|%s", "SEE YA|%s", "%s|SENT HOME",
			"TOO|EASY", "ONE|TAP", "SIT|DOWN", "NEXT|PLEASE", "%s|NO CHANCE", "WRONG|PLAYER", "%s|OUT",
		});
		GENERAL.put(Moment.PLAYER, new String[] {
			"%s|ELIMINATED", "GG|%s", "%s|OUTPLAYED", "SORRY|%s", "NICE TRY|%s", "%s|BACK TO SPAWN", "GOOD FIGHT|%s",
			"%s|NEEDS PRACTICE", "BETTER LUCK|NEXT TIME", "WHO'S|NEXT", "%s|DENIED",
		});
		GENERAL.put(Moment.BOSS, new String[] {
			"%s|DEFEATED", "FINAL BOSS|DOWN", "BOSS|FIGHT WON", "%s|IS HISTORY", "THE BIGGER|THEY ARE", "%s|CONQUERED",
			"LEGEND|STATUS", "WORLD|SAVED",
		});
		GENERAL.put(Moment.MACE, new String[] {
			"MACE|SMASH", "FROM|ABOVE", "LOOK|UP", "%s|FLATTENED", "GRAVITY|WINS", "SPECIAL|DELIVERY", "BONK", "DROP|THE MACE",
			"%s|PANCAKE", "INCOMING",
		});
		GENERAL.put(Moment.CRITICAL, new String[] {
			"CRITICAL", "CLEAN|HIT", "PERFECT|TIMING", "RIGHT|THERE", "CRIT|MACHINE", "THAT|HURT", "PRECISION",
		});
		GENERAL.put(Moment.TOTEM, new String[] {
			"NOT|TODAY", "STILL|STANDING", "NICE|TRY", "PLOT|TWIST", "ONE MORE|LIFE", "GUESS WHO'S|BACK", "NOT|YET",
			"TOTEM|DIFF", "YOU|MISSED", "CAN'T|STOP ME",
		});
		GENERAL.put(Moment.DEATH, new String[] {
			"GG", "MY|BAD", "WE GO|AGAIN", "RESPAWN|TIME", "OOPS", "THAT WAS|LAG", "WORTH|IT", "PLAN|B",
		});
		GENERAL.put(Moment.BOOM, new String[] {
			"BOOM", "KA|BOOM", "3 2 1|BOOM", "WATCH|OUT", "LIGHT|IT UP", "NO|SURVIVORS", "STAND|BACK", "WHO PUT|TNT THERE",
			"FIRE IN|THE HOLE",
		});
		GENERAL.put(Moment.MANUAL, new String[] {
			"WATCH|THIS", "MAIN|CHARACTER", "DID YOU|SEE THAT", "WAIT|FOR IT", "TOO|SMOOTH", "JUST|BUILT DIFFERENT", "NO|WAY",
			"CAUGHT|IN 4K", "THAT'S|HOW",
		});

		style(Style.PHONK, new String[] {"NO|MERCY", "%s|DELETED", "UNTOUCHABLE", "PURE|CHAOS", "DIFFERENT|BREED"},
			null, null,
			new String[] {"RUN IT BACK", "GG", "TOO EASY", "NO CAP"},
			new String[] {"SHEESH", "AGAIN", "TOO COLD", "INSANE", "NO WAY", "LOCKED IN"});
		style(Style.HYPER, new String[] {"SPEED|DIFF", "%s|YEETED", "BLINK|AND BYE", "TURBO|MODE", "ZOOM|BONK", "%s|ERROR 404"},
			new String[] {"HEY|YOU|READY|FOR|THIS|?", "3|2|1|GO|GO|GO", "TOO|FAST|TOO|LOUD|TOO|GOOD"}, null,
			new String[] {"AGAIN AGAIN", "BYE BYE", "OUT OF BREATH", "CTRL Z"},
			new String[] {"FASTER", "OMG", "WHAT", "AGAIN", "HYPER", "GO GO", "SUGAR RUSH", "ZOOM"});
		style(Style.EPIC, new String[] {"%s|HAS FALLEN", "THE LAST|STAND", "FOR|GLORY", "NO|RETREAT", "HONOR|EARNED", "%s|VANQUISHED"},
			new String[] {"THE LEGEND BEGINS", "ONE WORLD. ONE HERO.", "THE STORY SO FAR", "EVERY LEGEND STARTS SOMEWHERE"},
			new String[] {"THEY SAID|IT COULDN'T|BE DONE", "WHEN ALL|SEEMS LOST|RISE", "ONE CHANCE|ONE HERO|ONE WORLD"},
			new String[] {"THE END", "TO BE CONTINUED", "A LEGEND", "UNDEFEATED"},
			new String[] {"RISE", "UNBROKEN", "FEARLESS", "HOLD THE LINE", "VICTORY"});
		style(Style.MIDNIGHT, new String[] {"SLOWLY|GONE", "GOODNIGHT|%s", "JUST A|MEMORY", "LOST IN|THE MOMENT", "SWEET|DREAMS"},
			new String[] {"3 AM THOUGHTS", "REMEMBER THIS?", "ONE LAST NIGHT", "SOMEWHERE FAR AWAY"},
			new String[] {"I STILL|THINK ABOUT|THIS WORLD", "SOME DAYS|YOU NEVER|FORGET", "CLOSE|YOUR|EYES"},
			new String[] {"GOODNIGHT", "UNTIL NEXT TIME", "STAY A WHILE", "FADE OUT"},
			new String[] {"FLOATING", "DRIFTING", "SO CLOSE", "BREATHE", "STAY"});
		style(Style.DRILL, new String[] {"%s|DONE", "NO|TALKING", "ALL|SMOKE", "BIG|MOVES", "%s|CLOCKED OUT", "STAY|DOWN"},
			null, new String[] {"THEY|WANTED|SMOKE", "NO|MORE|GAMES", "WHO|TOLD|YOU", "PLAY|TIME|IS OVER"},
			new String[] {"CASE CLOSED", "NEXT", "THAT'S THAT", "NO COMMENT"},
			new String[] {"COLD", "MOVE", "SILENCE", "BIG STEP", "SAY LESS", "ON SIGHT"});
		style(Style.ARCADE, new String[] {"%s|K.O.", "+100|POINTS", "COMBO|X5", "NEW|HIGH SCORE", "LEVEL|UP", "%s|GAME OVER", "PERFECT|ROUND"},
			new String[] {"INSERT|COIN|PLAYER 1|READY|FIGHT", "PRESS|START|LEVEL 1|GO", "LOADING|. . .|READY|PLAYER 1"}, null,
			new String[] {"GAME OVER", "CONTINUE? 10", "YOU WIN", "NEW RECORD"},
			new String[] {"COMBO", "BONUS", "x10", "MULTI HIT", "POWER UP", "1UP"});
	}

	private static void style(Style style, String[] wins, String[] intro, String[] pause, String[] outro, String[] hype) {
		Map<Moment, String[]> map = new EnumMap<>(Moment.class);
		WINS.forEach(moment -> map.put(moment, wins));
		BY_STYLE.put(style, map);
		INTRO.put(style, intro);
		PAUSE.put(style, pause);
		OUTRO.put(style, outro);
		HYPE.put(style, hype);
	}

	private final Style style;
	private final Random random;
	private final Set<String> used = new HashSet<>();

	public Phrases(Style style, long seed) {
		this.style = style;
		random = new Random(seed);
	}

	/**
	 * One or two parts for a clip.
	 *
	 * @param subject who was beaten, or null
	 */
	public List<String> clip(Moment moment, String subject) {
		List<String> pool = new ArrayList<>(List.of(GENERAL.get(moment)));
		String[] own = BY_STYLE.get(style).get(moment);
		if (own != null) {
			// Twice, so that the edit sounds like its style.
			Collections.addAll(pool, own);
			Collections.addAll(pool, own);
		}
		if (subject == null) {
			pool.removeIf(phrase -> phrase.contains("%s"));
		}
		return split(pick(pool).replace("%s", subject == null ? "" : subject));
	}

	public List<String> intro() {
		return lines(INTRO);
	}

	public List<String> pause() {
		return lines(PAUSE);
	}

	public String outro() {
		return pick(List.of(OUTRO.get(style)));
	}

	/** One word for a clip that is shown again. */
	public String hype() {
		return pick(List.of(HYPE.get(style)));
	}

	private List<String> lines(Map<Style, String[]> map) {
		String[] choices = map.get(style);
		return choices == null ? List.of() : split(pick(List.of(choices)));
	}

	private static List<String> split(String phrase) {
		return List.of(phrase.toUpperCase(Locale.ROOT).split("\\|"));
	}

	/** Repeats itself only when everything was used. */
	private String pick(List<String> pool) {
		List<String> fresh = pool.stream().filter(phrase -> !used.contains(phrase)).toList();
		if (fresh.isEmpty()) {
			fresh = pool;
		}
		String choice = fresh.get(random.nextInt(fresh.size()));
		used.add(choice);
		return choice;
	}
}
