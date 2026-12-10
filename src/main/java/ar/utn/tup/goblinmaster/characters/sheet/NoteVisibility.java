package ar.utn.tup.goblinmaster.characters.sheet;

/**
 * Quién lee una nota de un personaje dentro de una campaña.
 * <ul>
 *   <li>DM_PRIVATE: solo el director (la escribe el director).</li>
 *   <li>SHARED: toda la mesa.</li>
 *   <li>PERSONAL: solo el autor; el director no la ve.</li>
 *   <li>PLAYERS: solo los jugadores, sin el director.</li>
 *   <li>PLAYER_DM: el autor, el director y el jugador del personaje; no los demás jugadores.</li>
 * </ul>
 */
public enum NoteVisibility { DM_PRIVATE, SHARED, PERSONAL, PLAYERS, PLAYER_DM }
