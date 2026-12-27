package dev.pelotasplus.historyline.english

import dev.pelotasplus.historyline.data.ItemWords
import dev.pelotasplus.historyline.data.MenuWords
import dev.pelotasplus.historyline.data.SAME

private fun item(vararg choices: String, help: List<String>) = ItemWords(choices.toList(), help)

/** By the numbers of MNUDATA.DAT. */
internal val MENU_WORDS = MenuWords(
    texts = listOf(
        "EMPTY", "PLEASE ENTER YOUR", "NAME IN THE LIST", "OF THE BEST !", SAME, "[THE BEST]", "[LOAD]",
        "[PLEASE ENTER]", "[THE NUMBER OF]", "[THE GAME]", SAME, "[SAVED GAME]", "[DOES NOT EXIST]",
        "[CHOOSE COUNTRY]", "[FRANCE]", "[GERMANY]",
    ),
    items = listOf(
        item("[START]", help = listOf("START OF THE GAME.", "START A NEW GAME.", "")),
        item("[LEVEL ", help = listOf("ENTER A LEVEL CODE.", "THE LEVEL DECIDES", "THE CAMPAIGN.")),
        item("[GAME SETUP]", help = listOf("SETTINGS OF THE GAME.", "SETS GENERAL", "VALUES OF THE GAME.")),
        item("[CONTROLS]", help = listOf("CONTROL SETTINGS.", "CHANGES HOW THE", "GAME IS CONTROLLED.")),
        item("[EXTRAS]", help = listOf("ADDITIONAL MENUS.", "SAVED GAMES AND", "LIST OF THE BEST.")),
        item("[EXIT]", help = listOf(" ", " ", " ")),
        item("[NORMAL PAL]", "[GARISH PAL]", "[MONOCHROME]", help = listOf("CHOOSE COLOURS.", "CHANGES THE COLOURS", "OF THE UNITS.")),
        item("[HUMAN]", "[COMPUTER]", help = listOf("PLAYER ONE.", "CHOOSE THE OPPONENT", "OF PLAYER TWO.")),
        item("[HUMAN]", "[COMPUTER]", help = listOf("PLAYER TWO.", "CHOOSE THE OPPONENT", "OF PLAYER ONE.")),
        item("[ALL DEPOTS]", "[OWN DEPOTS]", help = listOf("BUILDING INFORMATION.", "A LOOK INTO THE", "BUILDINGS OF OTHERS.")),
        item(
            "[NO LIMIT]", "[MOVE LIMIT 4]", "[MOVE LIMIT 8]", "[MOVE LIMIT 16]",
            help = listOf("MOVE LIMIT.", "LIMITS THE NUMBER", "OF YOUR ACTIONS."),
        ),
        item("[BATTLES ON]", "[BATTLES OFF]", help = listOf("BATTLE SCENES.", "TURNS THE SCENES", "ON OR OFF.")),
        item("[SHOW LIST]", help = listOf("SHOW THE BEST.", "LIST OF THE BEST", "FOR THIS LEVEL.")),
        item("[LOAD GAME]", help = listOf("LOAD A SAVED GAME.", "LOADS A SAVED", "GAME FROM DISK.")),
        item("[MOUSE SIDE A]", "[MOUSE SIDE B]", help = listOf("WHICH SIDE ?", "PLAYER A OR B PLAYS", "WITH THE MOUSE.")),
        item("[MOUSE FAST]", "[MOUSE MEDIUM]", "[MOUSE SLOW]", help = listOf("MOUSE SPEED.", "HOW FAST THE MOUSE", "REACTS TO MOVEMENT.")),
        item("[EXIT TO DOS]", help = listOf("LEAVE THE GAME.", "", "")),
        item(" ", help = listOf("LEAVE THE GAME.", "GO TO THE", "EXIT MENU.")),
        item(" ", help = listOf("LEAVE THE MENU.", "GO BACK TO THE", "MAIN MENU.")),
    ),
    titles = listOf("EXIT MENU", "MAIN MENU", "GAME SETUP", "CONTROLS", "EXTRAS"),
)
