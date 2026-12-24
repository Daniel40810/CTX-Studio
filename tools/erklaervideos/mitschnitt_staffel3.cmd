@echo off
rem CTX Studio Deluxe: zweiter Mitschnitt, fuer die Folgen E08 Klassifikation, E09 Textanalyse und E10 SQL-Konsole.
rem Aufruf: Doppelklick genuegt. Ablauf wie in mitschnitt.cmd: CTX Studio startet, mit CTX_DEMO verbinden, den Rest macht es selbst.
rem Ergebnis: tools\erklaervideos\daten\mitschnitt_staffel3.jsonl. Dieser Teil liest nur, auch CTXS_EXPLAIN bleibt unberuehrt.
call "%~dp0mitschnitt.cmd" staffel3
